import { execFileSync } from 'node:child_process';
import { parseMarker } from './templates.mjs';

export const REQUIRED_PROJECT_FIELDS = {
  Status: { kind: 'singleSelect', options: ['Backlog', 'Ready', 'In progress', 'In review', 'Done'] },
  Priority: { kind: 'singleSelect', options: ['P0', 'P1', 'P2'] },
  Size: { kind: 'singleSelect', options: ['XS', 'S', 'M', 'L', 'XL'] },
  Estimate: { kind: 'number' },
  'Start date': { kind: 'date' },
  'Target date': { kind: 'date' },
};

const API_HEADERS = {
  'Content-Type': 'application/json',
  'X-GitHub-Api-Version': '2022-11-28',
};

function authHeaders(token) {
  return {
    Authorization: `Bearer ${token}`,
    ...API_HEADERS,
  };
}

function deriveFieldKind(node) {
  if (node.dataType === 'NUMBER') return 'number';
  if (node.dataType === 'DATE') return 'date';
  if (node.dataType === 'SINGLE_SELECT' || Array.isArray(node.options)) return 'singleSelect';
  return 'unknown';
}

export function validateProject({ id, title, fields } = {}, { expectedTitle } = {}) {
  const failures = [];

  const actualTitle = typeof title === 'string' ? title.trim() : '';
  const wantedTitle = typeof expectedTitle === 'string' ? expectedTitle.trim() : '';
  if (actualTitle !== wantedTitle) {
    failures.push(`FAIL project title mismatch: expected "${wantedTitle}", got "${actualTitle}"`);
  }

  const nodesByName = new Map();
  for (const node of Array.isArray(fields) ? fields : []) {
    if (node && typeof node.name === 'string') {
      nodesByName.set(node.name, node);
    }
  }

  const resolvedFields = {};
  for (const [name, spec] of Object.entries(REQUIRED_PROJECT_FIELDS)) {
    const node = nodesByName.get(name);
    if (!node) {
      failures.push(`FAIL missing required field: ${name}`);
      continue;
    }

    const kind = deriveFieldKind(node);
    if (kind !== spec.kind) {
      failures.push(`FAIL required field "${name}" has kind "${kind}", expected "${spec.kind}"`);
    }

    if (spec.kind === 'singleSelect') {
      const options = Array.isArray(node.options) ? node.options : [];
      if (options.length === 0) {
        failures.push(`FAIL field "${name}" is missing options`);
      }
      const optionsByLabel = {};
      for (const option of options) {
        if (option && typeof option.name === 'string') {
          optionsByLabel[option.name] = option.id;
        }
      }
      for (const label of spec.options) {
        if (!(label in optionsByLabel)) {
          failures.push(`FAIL field "${name}" is missing option: ${label}`);
        }
      }
      resolvedFields[name] = { id: node.id, name, kind, optionsByLabel };
    } else {
      resolvedFields[name] = { id: node.id, name, kind };
    }
  }

  if (failures.length > 0) {
    throw new Error(`Project validation failed:\n${failures.join('\n')}`);
  }

  return { id, title, fields: resolvedFields };
}

const DATE_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

function isValidIsoDate(value) {
  if (typeof value !== 'string' || !DATE_PATTERN.test(value)) return false;
  const [year, month, day] = value.split('-').map(Number);
  const date = new Date(Date.UTC(year, month - 1, day));
  return (
    date.getUTCFullYear() === year &&
    date.getUTCMonth() === month - 1 &&
    date.getUTCDate() === day
  );
}

export function fieldValue(field, value) {
  const kind = field?.kind;
  const name = field?.name ?? '<unknown>';

  if (kind === 'singleSelect') {
    const optionId = field?.optionsByLabel?.[value];
    if (typeof optionId !== 'string') {
      throw new Error(`Invalid option "${value}" for field "${name}"`);
    }
    return { singleSelectOptionId: optionId };
  }

  if (kind === 'number') {
    if (typeof value !== 'number' || !Number.isFinite(value)) {
      throw new Error(`Field "${name}" expects a finite number, got ${JSON.stringify(value)}`);
    }
    return { number: value };
  }

  if (kind === 'date') {
    if (!isValidIsoDate(value)) {
      throw new Error(`Field "${name}" expects a YYYY-MM-DD date, got ${JSON.stringify(value)}`);
    }
    return { date: value };
  }

  throw new Error(`Field "${name}" has unsupported kind "${kind}"`);
}

export function createGitHubClient({ token, fetchImpl = globalThis.fetch } = {}) {
  if (!token) {
    throw new Error('GitHub client requires a token');
  }
  if (typeof fetchImpl !== 'function') {
    throw new Error('GitHub client requires a fetch implementation');
  }

  async function graphql(query, variables = {}) {
    const response = await fetchImpl('https://api.github.com/graphql', {
      method: 'POST',
      headers: authHeaders(token),
      body: JSON.stringify({ query, variables }),
    });
    const text = await response.text();
    let payload;
    try {
      payload = text ? JSON.parse(text) : {};
    } catch {
      throw new Error(`GitHub GraphQL HTTP ${response.status}: ${text}`);
    }

    if (Array.isArray(payload.errors) && payload.errors.length > 0) {
      const messages = payload.errors.map(error => error?.message ?? String(error));
      throw new Error(`GitHub GraphQL errors: ${messages.join('; ')}`);
    }
    if (!response.ok) {
      throw new Error(`GitHub GraphQL HTTP ${response.status}: ${text}`);
    }
    return payload.data;
  }

  async function rest(method, path, body) {
    const response = await fetchImpl(`https://api.github.com${path}`, {
      method,
      headers: authHeaders(token),
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    const text = await response.text();
    if (!response.ok) {
      throw new Error(`GitHub REST ${method} ${path} failed with HTTP ${response.status}: ${text}`);
    }
    if (!text) return null;
    return JSON.parse(text);
  }

  return { graphql, rest };
}

export function readGhAuth({ execImpl = execFileSync } = {}) {
  const token = String(
    execImpl('gh', ['auth', 'token'], { encoding: 'utf8' }) ?? '',
  ).trim();
  const repo = String(
    execImpl('gh', ['repo', 'view', '--json', 'nameWithOwner', '-q', '.nameWithOwner'], {
      encoding: 'utf8',
    }) ?? '',
  ).trim();

  if (!token) {
    throw new Error('gh auth token returned an empty token; run `gh auth login` first');
  }
  if (!repo || !repo.includes('/')) {
    throw new Error(`gh repo view returned an invalid repository: "${repo}"`);
  }
  return { token, repo };
}

export function findIssueByMarker(issues, key) {
  if (!Array.isArray(issues)) return null;
  for (const issue of issues) {
    const body = issue?.body ?? '';
    const marker = parseMarker(body);
    if (marker?.key === key) {
      return issue;
    }
  }
  return null;
}

export function parseIssueNode(node = {}) {
  return {
    number: node.number,
    nodeId: node.nodeId ?? node.node_id ?? node.id,
    title: node.title,
    body: node.body ?? '',
    state: node.state,
  };
}
