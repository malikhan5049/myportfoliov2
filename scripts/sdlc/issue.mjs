import { readFileSync, statSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { parseDocument } from 'yaml';
import { APP_KEYS, loadProjectsConfig, parseScopes, resolveTargets, resolveTaskTargets, validateProjectsConfig } from './config.mjs';
import {
  createGitHubClient,
  fieldValue,
  findIssueByMarker,
  parseIssueNode,
  readGhAuth,
  REQUIRED_PROJECT_FIELDS,
  validateProject,
} from './github.mjs';
import { parsePlanTasks, planTaskKey } from './plan.mjs';
import { appendMarker, deriveKey, parseMarker, renderPlanTaskBody, stripSyncMarkers, syncMarker } from './templates.mjs';

const ROOT = resolve(dirname(fileURLToPath(import.meta.url)), '..', '..');

const COMMANDS = new Set(['create', 'update', 'plan-tasks']);
const BOOLEAN_FLAGS = new Set(['dry-run', 'json']);
const REPEATABLE_FLAGS = new Set(['assignee', 'append-link']);
const GLOBAL_FLAGS = ['config', 'dryRun', 'json'];

const ALLOWED_FLAGS = {
  create: new Set([
    ...GLOBAL_FLAGS,
    'scope',
    'template',
    'title',
    'bodyFile',
    'key',
    'assignee',
    'status',
    'priority',
    'size',
    'estimate',
    'start',
    'target',
  ]),
  update: new Set([
    ...GLOBAL_FLAGS,
    'issue',
    'title',
    'bodyFile',
    'appendLink',
    'comment',
    'status',
    'priority',
    'size',
    'estimate',
    'start',
    'target',
    'assignee',
    'state',
    'stateReason',
  ]),
  'plan-tasks': new Set([...GLOBAL_FLAGS, 'slice', 'plan', 'status']),
};

const PROJECT_QUERY = `query($login: String!, $number: Int!) {
  user(login: $login) {
    projectV2(number: $number) {
      id
      title
      fields(first: 50) {
        nodes {
          ... on ProjectV2Field { id name dataType }
          ... on ProjectV2SingleSelectField { id name dataType options { id name } }
        }
      }
    }
  }
}`;

const PROJECT_ITEMS_QUERY = `query($login: String!, $number: Int!, $cursor: String) {
  user(login: $login) {
    projectV2(number: $number) {
      items(first: 100, after: $cursor) {
        pageInfo { hasNextPage endCursor }
        nodes { id content { ... on Issue { number } } }
      }
    }
  }
}`;

const ADD_PROJECT_ITEM_MUTATION = `mutation($projectId: ID!, $contentId: ID!) {
  addProjectV2ItemById(input: { projectId: $projectId, contentId: $contentId }) {
    item { id }
  }
}`;

const UPDATE_FIELD_MUTATION = `mutation($projectId: ID!, $itemId: ID!, $fieldId: ID!, $value: ProjectV2FieldValue!) {
  updateProjectV2ItemFieldValue(input: { projectId: $projectId, itemId: $itemId, fieldId: $fieldId, value: $value }) {
    projectV2Item { id }
  }
}`;

const SUB_ISSUES_QUERY = `query($owner: String!, $name: String!, $number: Int!) {
  repository(owner: $owner, name: $name) {
    issue(number: $number) {
      id
      number
      title
      body
      url
      subIssues(first: 100) {
        nodes { id number title body }
      }
    }
  }
}`;

const ADD_SUB_ISSUE_MUTATION = `mutation($issueId: ID!, $subIssueId: ID!) {
  addSubIssue(input: { issueId: $issueId, subIssueId: $subIssueId }) {
    issue { id }
    subIssue { id }
  }
}`;

function toCamelFlag(name) {
  return name
    .split('-')
    .map((part, index) => (index === 0 ? part : part.charAt(0).toUpperCase() + part.slice(1)))
    .join('');
}

export function parseArgs(argv) {
  const args = Array.isArray(argv) ? [...argv] : [];
  const command = args.shift();
  if (!command || !COMMANDS.has(command)) {
    throw new Error(`Unknown command: ${command ?? '<empty>'} (expected create, update or plan-tasks)`);
  }
  const allowed = ALLOWED_FLAGS[command];
  const options = {};

  while (args.length > 0) {
    const token = args.shift();
    if (typeof token !== 'string' || !token.startsWith('--')) {
      throw new Error(`Unexpected argument for ${command}: ${token}`);
    }
    const flag = token.slice(2);
    if (!flag) {
      throw new Error(`Invalid empty flag for ${command}`);
    }
    const name = toCamelFlag(flag);
    if (!allowed.has(name)) {
      throw new Error(`Unknown flag for ${command}: --${flag}`);
    }
    if (BOOLEAN_FLAGS.has(flag)) {
      options[name] = true;
      continue;
    }
    const value = args.shift();
    if (value === undefined || value.startsWith('--')) {
      throw new Error(`Missing value for --${flag}`);
    }
    if (REPEATABLE_FLAGS.has(flag)) {
      if (!Array.isArray(options[name])) options[name] = [];
      options[name].push(value);
    } else {
      options[name] = value;
    }
  }

  if (command === 'update' && !options.issue) {
    throw new Error('update requires --issue <number>');
  }
  if (command === 'plan-tasks') {
    if (!options.slice) throw new Error('plan-tasks requires --slice <number>');
    if (!options.plan) throw new Error('plan-tasks requires --plan <path>');
  }

  return { command, options };
}

export function resolveCreateOutcome({ existing } = {}) {
  if (!existing) return { mode: 'create' };
  const issueNumber = existing.number;
  if (!Number.isInteger(issueNumber) || issueNumber <= 0) {
    throw new Error('Existing marked issue is missing a valid number');
  }
  return { mode: 'update', issueNumber };
}

export function matchTaskIssue(subIssues, key) {
  if (!Array.isArray(subIssues)) return null;
  for (const issue of subIssues) {
    const marker = parseMarker(issue?.body ?? '');
    if (marker?.key === key) return issue;
  }
  return null;
}

export function planTaskProjectSync({ hasItem, explicitStatus, status }) {
  if (!hasItem) {
    return { addItem: true, fields: { Status: status } };
  }
  if (explicitStatus) {
    return { addItem: false, fields: { Status: status } };
  }
  return { addItem: false, fields: {} };
}

function parsePositiveInt(value, flag) {
  const number = Number(value);
  if (!Number.isInteger(number) || number <= 0) {
    throw new Error(`${flag} must be a positive integer, got ${JSON.stringify(value)}`);
  }
  return number;
}

function isValidIsoDate(value) {
  if (typeof value !== 'string' || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const [year, month, day] = value.split('-').map(Number);
  const date = new Date(Date.UTC(year, month - 1, day));
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day;
}

function validateOptionValue(fieldName, value) {
  const spec = REQUIRED_PROJECT_FIELDS[fieldName];
  if (spec.kind === 'singleSelect') {
    if (!spec.options.includes(value)) {
      throw new Error(`Invalid ${fieldName} "${value}"; expected one of: ${spec.options.join(', ')}`);
    }
    return value;
  }
  return value;
}

function collectFieldValues(options) {
  const values = {};
  if (options.status !== undefined) {
    values.Status = validateOptionValue('Status', options.status);
  }
  if (options.priority !== undefined) {
    values.Priority = validateOptionValue('Priority', options.priority);
  }
  if (options.size !== undefined) {
    values.Size = validateOptionValue('Size', options.size);
  }
  if (options.estimate !== undefined) {
    const estimate = Number(options.estimate);
    if (String(options.estimate).trim() === '' || !Number.isFinite(estimate)) {
      throw new Error(`Invalid Estimate "${options.estimate}"; expected a finite number`);
    }
    values.Estimate = estimate;
  }
  if (options.start !== undefined) {
    if (!isValidIsoDate(options.start)) {
      throw new Error(`Invalid Start date "${options.start}"; expected YYYY-MM-DD`);
    }
    values['Start date'] = options.start;
  }
  if (options.target !== undefined) {
    if (!isValidIsoDate(options.target)) {
      throw new Error(`Invalid Target date "${options.target}"; expected YYYY-MM-DD`);
    }
    values['Target date'] = options.target;
  }
  return values;
}

export function resolveUpdateFieldValues(options) {
  const values = collectFieldValues(options);
  if (options.state === 'closed' && options.status === undefined) {
    values.Status = validateOptionValue('Status', 'Done');
  }
  return values;
}

function readBodyFile(source) {
  if (source === '-') return readFileSync(0, 'utf8');
  return readFileSync(resolve(source), 'utf8');
}

function loadConfig(options) {
  if (!options.config) return loadProjectsConfig();
  const configPath = resolve(options.config);
  if (statSync(configPath).isDirectory()) {
    return loadProjectsConfig(configPath);
  }
  const doc = parseDocument(readFileSync(configPath, 'utf8'));
  if (doc.errors.length > 0) {
    throw new Error(doc.errors.map(error => `FAIL parse: ${error.message}`).join('\n'));
  }
  const config = doc.toJS();
  const failures = validateProjectsConfig(config);
  if (failures.length > 0) {
    throw new Error(failures.join('\n'));
  }
  return config;
}

function configuredProjects(config) {
  const projects = [];
  for (const key of APP_KEYS) {
    const entry = config.apps?.[key];
    if (entry?.enabled === true && Number.isInteger(entry.project_number) && entry.project_number > 0 && entry.title) {
      projects.push({ scope: key, title: entry.title, number: entry.project_number });
    }
  }
  const umbrella = config.umbrella;
  if (umbrella?.enabled === true && Number.isInteger(umbrella.project_number) && umbrella.project_number > 0 && umbrella.title) {
    projects.push({ scope: 'umbrella', title: umbrella.title, number: umbrella.project_number });
  }
  return projects;
}

async function loadProject(client, owner, target) {
  const data = await client.graphql(PROJECT_QUERY, { login: owner, number: target.number });
  const node = data?.user?.projectV2;
  if (!node) {
    throw new Error(`GitHub project ${target.number} not found for owner ${owner}`);
  }
  const validated = validateProject({ id: node.id, title: node.title, fields: node.fields?.nodes ?? [] }, { expectedTitle: target.title });
  return { ...validated, scope: target.scope, number: target.number };
}

async function findProjectItemId(client, owner, projectNumber, issueNumber) {
  let cursor = null;
  for (;;) {
    const data = await client.graphql(PROJECT_ITEMS_QUERY, { login: owner, number: projectNumber, cursor });
    const items = data?.user?.projectV2?.items;
    if (!items) {
      throw new Error(`GitHub project ${projectNumber} items could not be read`);
    }
    for (const node of items.nodes ?? []) {
      if (node?.content?.number === issueNumber) {
        return node.id;
      }
    }
    if (!items.pageInfo?.hasNextPage) return null;
    cursor = items.pageInfo.endCursor;
  }
}

async function addProjectItem(client, project, contentId) {
  const data = await client.graphql(ADD_PROJECT_ITEM_MUTATION, { projectId: project.id, contentId });
  const itemId = data?.addProjectV2ItemById?.item?.id;
  if (!itemId) {
    throw new Error(`Adding content to project ${project.number} returned no item id`);
  }
  return itemId;
}

async function setProjectFields(client, project, itemId, values) {
  for (const [name, value] of Object.entries(values)) {
    const field = project.fields?.[name];
    if (!field) {
      throw new Error(`Project ${project.number} is missing field "${name}"`);
    }
    await client.graphql(UPDATE_FIELD_MUTATION, {
      projectId: project.id,
      itemId,
      fieldId: field.id,
      value: fieldValue(field, value),
    });
  }
}

async function listAllIssues(client, repo) {
  const issues = [];
  for (let page = 1; ; page += 1) {
    const batch = await client.rest('GET', `/repos/${repo}/issues?state=all&per_page=100&page=${page}`);
    if (!Array.isArray(batch) || batch.length === 0) break;
    issues.push(...batch);
    if (batch.length < 100) break;
  }
  return issues;
}

export function appendLinkToBody(body, line) {
  const item = `- ${line}`;
  const trimmedItem = item.trim();
  if (
    String(body)
      .split(/\r?\n/)
      .some(existing => existing.trim() === trimmedItem)
  ) {
    return body;
  }
  const markerMatch = /<!--\s*sdlc-sync[^>]*-->/.exec(body);
  if (markerMatch) {
    const before = body.slice(0, markerMatch.index).replace(/\s+$/, '');
    const marker = markerMatch[0];
    const after = body.slice(markerMatch.index + marker.length).trim();
    const head = before ? `${before}\n\n${item}\n\n${marker}` : `${item}\n\n${marker}`;
    return after ? `${head}\n\n${after}` : head;
  }
  const trimmed = String(body).replace(/\s+$/, '');
  return trimmed ? `${trimmed}\n${item}` : item;
}

export function resolveBodyFileUpdate(body, existingMarker) {
  const stripped = stripSyncMarkers(body);
  if (!existingMarker) return stripped;
  return appendMarker(stripped, syncMarker({ key: existingMarker.key, scopes: existingMarker.scopes }));
}

function projectSummary(projects) {
  return projects.map(project => ({ scope: project.scope, title: project.title, number: project.number }));
}

async function runCreate(options) {
  const config = loadConfig(options);
  if (!options.scope) throw new Error('create requires --scope');
  if (!options.template) throw new Error('create requires --template');
  if (!['feature', 'task'].includes(options.template)) {
    throw new Error(`Invalid template "${options.template}"; expected feature or task`);
  }
  if (!options.title) throw new Error('create requires --title');
  if (!options.bodyFile) throw new Error('create requires --body-file');

  const scopes = parseScopes(options.scope);
  const { projects: targets, skipped } = resolveTargets(config, scopes);
  const fieldValues = collectFieldValues(options);
  const inputBody = readBodyFile(options.bodyFile);
  const key = options.key || deriveKey(scopes, options.title);
  const marker = syncMarker({ key, scopes });
  const body = appendMarker(inputBody, marker);
  const assignees = options.assignee ?? [];
  const dryRun = Boolean(options.dryRun);

  const actions = [
    { action: 'find-issue-by-marker', key },
    { action: 'create-issue-or-update-existing', title: options.title, key },
    ...targets.map(target => ({
      action: 'sync-project-item',
      project: target.number,
      fields: Object.keys(fieldValues),
    })),
  ];

  const result = {
    command: 'create',
    dryRun,
    mode: 'create',
    key,
    body,
    title: options.title,
    issue: null,
    number: null,
    url: null,
    created: false,
    projects: projectSummary(targets),
    skipped,
    actions,
  };

  if (dryRun) return result;

  const { token, repo } = readGhAuth();
  const client = createGitHubClient({ token });
  const validatedProjects = [];
  for (const target of targets) {
    validatedProjects.push(await loadProject(client, config.owner, target));
  }

  const existing = findIssueByMarker(await listAllIssues(client, repo), key);
  const outcome = resolveCreateOutcome({ existing });

  if (outcome.mode === 'update') {
    const existingIssue = parseIssueNode(existing);
    const patch = { title: options.title, body };
    if (assignees.length > 0) patch.assignees = assignees;
    await client.rest('PATCH', `/repos/${repo}/issues/${outcome.issueNumber}`, patch);
    for (const project of validatedProjects) {
      let itemId = await findProjectItemId(client, config.owner, project.number, outcome.issueNumber);
      if (!itemId) {
        itemId = await addProjectItem(client, project, existingIssue.nodeId);
      }
      if (Object.keys(fieldValues).length > 0) {
        await setProjectFields(client, project, itemId, fieldValues);
      }
    }
    return {
      ...result,
      mode: 'update',
      issue: outcome.issueNumber,
      number: outcome.issueNumber,
      url: existing.html_url ?? existing.url ?? null,
      created: false,
    };
  }

  const created = await client.rest('POST', `/repos/${repo}/issues`, {
    title: options.title,
    body,
    ...(assignees.length > 0 ? { assignees } : {}),
  });
  for (const project of validatedProjects) {
    const itemId = await addProjectItem(client, project, created.node_id);
    if (Object.keys(fieldValues).length > 0) {
      await setProjectFields(client, project, itemId, fieldValues);
    }
  }
  return {
    ...result,
    mode: 'create',
    issue: created.number,
    number: created.number,
    url: created.html_url ?? null,
    created: true,
    actions: [...actions, { action: 'created', number: created.number }],
  };
}

async function runUpdate(options) {
  const issueNumber = parsePositiveInt(options.issue, '--issue');
  const config = loadConfig(options);
  const fieldValues = resolveUpdateFieldValues(options);
  const dryRun = Boolean(options.dryRun);

  if (options.state !== undefined && !['open', 'closed'].includes(options.state)) {
    throw new Error(`Invalid state "${options.state}"; expected open or closed`);
  }
  if (options.stateReason !== undefined) {
    if (!['completed', 'not_planned'].includes(options.stateReason)) {
      throw new Error(`Invalid state reason "${options.stateReason}"; expected completed or not_planned`);
    }
    if (options.state !== 'closed') {
      throw new Error('--state-reason requires --state closed');
    }
  }

  const appendLinks = options.appendLink ?? [];
  const assignees = options.assignee ?? [];

  const { token, repo } = readGhAuth();
  const client = createGitHubClient({ token });
  const issue = await client.rest('GET', `/repos/${repo}/issues/${issueNumber}`);
  const existingMarker = parseMarker(issue.body ?? '');
  let body = issue.body ?? '';

  if (options.bodyFile) {
    body = resolveBodyFileUpdate(readBodyFile(options.bodyFile), existingMarker);
  }
  for (const line of appendLinks) {
    body = appendLinkToBody(body, line);
  }

  const patch = {};
  if (options.title !== undefined) patch.title = options.title;
  if (body !== (issue.body ?? '')) patch.body = body;
  if (assignees.length > 0) patch.assignees = assignees;
  if (options.state !== undefined) patch.state = options.state;
  if (options.state === 'closed' && options.stateReason !== undefined) {
    patch.state_reason = options.stateReason;
  }

  const actions = [];
  if (Object.keys(patch).length > 0) {
    actions.push({ action: 'update-issue', number: issueNumber, fields: Object.keys(patch) });
  }
  if (options.comment !== undefined) {
    actions.push({ action: 'add-comment', number: issueNumber });
  }

  const projectUpdates = [];
  const skipped = [];
  if (Object.keys(fieldValues).length > 0) {
    for (const target of configuredProjects(config)) {
      const project = await loadProject(client, config.owner, target);
      const itemId = await findProjectItemId(client, config.owner, project.number, issueNumber);
      if (!itemId) {
        skipped.push({ scope: target.scope, reason: 'not-in-project' });
        continue;
      }
      projectUpdates.push({ project, itemId });
      for (const [fieldName, value] of Object.entries(fieldValues)) {
        actions.push({ action: 'set-field', project: project.number, field: fieldName, value });
      }
    }
  }

  const result = {
    command: 'update',
    dryRun,
    key: existingMarker?.key ?? null,
    issue: issueNumber,
    number: issueNumber,
    url: issue.html_url ?? null,
    projects: projectUpdates.map(entry => ({
      scope: entry.project.scope,
      title: entry.project.title,
      number: entry.project.number,
    })),
    skipped,
    actions,
  };
  if (options.bodyFile || appendLinks.length > 0) {
    result.body = body;
  }

  if (dryRun) return result;

  if (Object.keys(patch).length > 0) {
    await client.rest('PATCH', `/repos/${repo}/issues/${issueNumber}`, patch);
  }
  if (options.comment !== undefined) {
    await client.rest('POST', `/repos/${repo}/issues/${issueNumber}/comments`, { body: options.comment });
  }
  for (const { project, itemId } of projectUpdates) {
    await setProjectFields(client, project, itemId, fieldValues);
  }

  return result;
}

async function runPlanTasks(options) {
  const sliceNumber = parsePositiveInt(options.slice, '--slice');
  const explicitStatus = options.status !== undefined;
  const status = validateOptionValue('Status', options.status ?? 'Backlog');
  const planPath = options.plan;
  const dryRun = Boolean(options.dryRun);
  const markdown = readFileSync(resolve(ROOT, planPath), 'utf8');
  const planTasks = parsePlanTasks(markdown);
  const config = loadConfig(options);

  const { token, repo } = readGhAuth();
  const client = createGitHubClient({ token });
  const [owner, name] = repo.split('/');

  const data = await client.graphql(SUB_ISSUES_QUERY, { owner, name, number: sliceNumber });
  const sliceIssue = data?.repository?.issue;
  if (!sliceIssue) {
    throw new Error(`Issue #${sliceNumber} not found in ${repo}`);
  }
  const sliceMarker = parseMarker(sliceIssue.body ?? '');
  if (!sliceMarker) {
    throw new Error(`Slice issue #${sliceNumber} is missing an SDLC sync marker`);
  }

  const scopes = sliceMarker.scopes;
  const { projects: targets, skipped } = resolveTaskTargets(config, scopes);
  const subIssues = sliceIssue.subIssues?.nodes ?? [];

  const validatedProjects = [];
  for (const target of targets) {
    validatedProjects.push(await loadProject(client, config.owner, target));
  }

  const tasks = [];
  const actions = [];

  for (const planTask of planTasks) {
    const key = planTaskKey(planPath, planTask.n);
    const title = `Task ${planTask.n}: ${planTask.title}`;
    const body = appendMarker(renderPlanTaskBody({ planPath, planTask, sliceNumber }), syncMarker({ key, scopes }));
    const existing = matchTaskIssue(subIssues, key);

    let issueNumber = null;
    let nodeId = null;

    if (!existing) {
      const entry = { number: null, key, title, action: 'create', url: null };
      tasks.push(entry);
      actions.push({ action: 'create-task-issue', key, title });
      if (!dryRun) {
        const created = await client.rest('POST', `/repos/${repo}/issues`, { title, body });
        await client.graphql(ADD_SUB_ISSUE_MUTATION, {
          issueId: sliceIssue.id,
          subIssueId: created.node_id,
        });
        entry.number = created.number;
        entry.url = created.html_url ?? null;
        issueNumber = created.number;
        nodeId = created.node_id;
        actions.push({ action: 'link-sub-issue', parent: sliceNumber, subIssue: created.number });
      }
    } else {
      issueNumber = existing.number;
      nodeId = existing.id ?? null;
      const changed = (existing.title ?? '') !== title || (existing.body ?? '') !== body;
      if (changed) {
        tasks.push({ number: existing.number, key, title, action: 'update', url: null });
        actions.push({ action: 'update-task-issue', number: existing.number, key, title });
        if (!dryRun) {
          await client.rest('PATCH', `/repos/${repo}/issues/${existing.number}`, { title, body });
        }
      } else {
        tasks.push({ number: existing.number, key, title, action: 'unchanged', url: null });
      }
    }

    for (const project of validatedProjects) {
      let itemId = null;
      if (existing && issueNumber !== null) {
        itemId = await findProjectItemId(client, config.owner, project.number, issueNumber);
      }
      const plan = planTaskProjectSync({ hasItem: itemId !== null, explicitStatus, status });
      if (plan.addItem) {
        actions.push({ action: 'add-task-project-item', project: project.number, key, number: issueNumber });
        if (!dryRun) {
          if (!nodeId) {
            throw new Error(`Task issue #${issueNumber} is missing a node id; cannot add it to project ${project.number}`);
          }
          itemId = await addProjectItem(client, project, nodeId);
        }
      }
      for (const [field, value] of Object.entries(plan.fields)) {
        actions.push({ action: 'set-field', project: project.number, key, number: issueNumber, field, value });
      }
      if (!dryRun && itemId && Object.keys(plan.fields).length > 0) {
        await setProjectFields(client, project, itemId, plan.fields);
      }
    }
  }

  return {
    command: 'plan-tasks',
    dryRun,
    key: sliceMarker.key,
    issue: sliceNumber,
    number: sliceNumber,
    url: sliceIssue.url ?? null,
    projects: projectSummary(targets),
    skipped,
    tasks,
    actions,
  };
}

function formatHumanResult(result) {
  if (result.dryRun) {
    const lines = [`DRY RUN ${result.command}${result.key ? ` ${result.key}` : ''}`];
    for (const action of result.actions ?? []) {
      lines.push(`  - ${JSON.stringify(action)}`);
    }
    return lines.join('\n');
  }
  const urls = [];
  if (result.url) urls.push(result.url);
  for (const task of result.tasks ?? []) {
    if (task.url && !urls.includes(task.url)) urls.push(task.url);
  }
  return urls.length > 0 ? urls.join('\n') : `${result.command} complete`;
}

export async function main(argv = process.argv.slice(2)) {
  const parsed = parseArgs(argv);
  let result;
  if (parsed.command === 'create') {
    result = await runCreate(parsed.options);
  } else if (parsed.command === 'update') {
    result = await runUpdate(parsed.options);
  } else {
    result = await runPlanTasks(parsed.options);
  }

  if (parsed.options.json) {
    process.stdout.write(`${JSON.stringify(result, null, 2)}\n`);
  } else {
    process.stdout.write(`${formatHumanResult(result)}\n`);
  }
  return result;
}

const isMain = process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url);
if (isMain) {
  main().catch(error => {
    process.stderr.write(`FAIL ${error.message}\n`);
    process.exit(1);
  });
}
