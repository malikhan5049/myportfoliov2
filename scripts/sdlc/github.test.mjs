import assert from 'node:assert/strict';
import test from 'node:test';
import {
  createGitHubClient,
  fieldValue,
  findIssueByMarker,
  parseIssueNode,
  readGhAuth,
  REQUIRED_PROJECT_FIELDS,
  validateProject,
} from './github.mjs';

const projectFields = [
  {
    id: 'f-status',
    name: 'Status',
    dataType: 'SINGLE_SELECT',
    options: ['Backlog', 'Ready', 'In progress', 'In review', 'Done'].map((name, i) => ({ id: `s${i}`, name })),
  },
  { id: 'f-priority', name: 'Priority', dataType: 'SINGLE_SELECT', options: ['P0', 'P1', 'P2'].map((name, i) => ({ id: `p${i}`, name })) },
  { id: 'f-size', name: 'Size', dataType: 'SINGLE_SELECT', options: ['XS', 'S', 'M', 'L', 'XL'].map((name, i) => ({ id: `z${i}`, name })) },
  { id: 'f-estimate', name: 'Estimate', dataType: 'NUMBER' },
  { id: 'f-start', name: 'Start date', dataType: 'DATE' },
  { id: 'f-target', name: 'Target date', dataType: 'DATE' },
];

test('validateProject accepts the expected field set and rejects title/field/option gaps', () => {
  const ok = validateProject({ id: 'PVT_1', title: 'MFG', fields: projectFields }, { expectedTitle: 'MFG' });
  assert.equal(ok.id, 'PVT_1');
  assert.equal(ok.fields.Status.optionsByLabel['In review'], 's3');
  assert.throws(() => validateProject({ id: 'PVT_1', title: 'Wrong', fields: projectFields }, { expectedTitle: 'MFG' }), /title/i);

  const missingField = projectFields.filter(f => f.name !== 'Target date');
  assert.throws(() => validateProject({ id: 'PVT_1', title: 'MFG', fields: missingField }, { expectedTitle: 'MFG' }), /Target date/);

  const missingOption = structuredClone(projectFields);
  missingOption[0].options = missingOption[0].options.filter(o => o.name !== 'In review');
  assert.throws(() => validateProject({ id: 'PVT_1', title: 'MFG', fields: missingOption }, { expectedTitle: 'MFG' }), /In review/);
});

test('fieldValue builds GraphQL value objects and rejects bad input', () => {
  const project = validateProject({ id: 'PVT_1', title: 'MFG', fields: projectFields }, { expectedTitle: 'MFG' });
  assert.deepEqual(fieldValue(project.fields.Status, 'In progress'), { singleSelectOptionId: 's2' });
  assert.deepEqual(fieldValue(project.fields.Estimate, 5), { number: 5 });
  assert.deepEqual(fieldValue(project.fields['Start date'], '2026-12-24'), { date: '2026-12-24' });
  assert.throws(() => fieldValue(project.fields.Status, 'Nope'), /option/i);
  assert.throws(() => fieldValue(project.fields.Estimate, 'five'), /number/i);
  assert.throws(() => fieldValue(project.fields['Start date'], '24-12-2026'), /date/i);
  assert.equal(Object.keys(REQUIRED_PROJECT_FIELDS).length, 6);
});

test('findIssueByMarker matches only the deterministic marker key, never an unmarked same-title issue', () => {
  const marked = { number: 41, title: 'Add view', body: 'Body\n\n<!-- sdlc-sync:v1 scope=mfg id=mfg:add-view -->' };
  const unmarked = { number: 7, title: 'Add view', body: 'Hand-written body' };
  assert.equal(findIssueByMarker([unmarked, marked], 'mfg:add-view'), marked);
  assert.equal(findIssueByMarker([unmarked], 'mfg:add-view'), null);
});

test('parseIssueNode normalizes REST issue payloads', () => {
  assert.deepEqual(parseIssueNode({ number: 41, node_id: 'I_41', title: 'T', body: 'B', state: 'open' }), {
    number: 41,
    nodeId: 'I_41',
    title: 'T',
    body: 'B',
    state: 'open',
  });
});

function fakeResponse(status, payload) {
  const text = typeof payload === 'string' ? payload : JSON.stringify(payload);
  return {
    ok: status >= 200 && status < 300,
    status,
    text: async () => text,
  };
}

test('createGitHubClient sends GraphQL requests with auth headers and variables', async () => {
  const calls = [];
  const client = createGitHubClient({
    token: 'tok-123',
    fetchImpl: async (url, init) => {
      calls.push({ url, init });
      return fakeResponse(200, { data: { viewer: { login: 'octocat' } } });
    },
  });

  const data = await client.graphql('query Viewer($n: Int!) { viewer { login } }', { n: 1 });

  assert.deepEqual(data, { viewer: { login: 'octocat' } });
  assert.equal(calls.length, 1);
  assert.equal(calls[0].url, 'https://api.github.com/graphql');
  assert.equal(calls[0].init.method, 'POST');
  assert.equal(calls[0].init.headers.Authorization, 'Bearer tok-123');
  assert.equal(calls[0].init.headers['Content-Type'], 'application/json');
  assert.equal(calls[0].init.headers['X-GitHub-Api-Version'], '2022-11-28');
  assert.deepEqual(JSON.parse(calls[0].init.body), {
    query: 'query Viewer($n: Int!) { viewer { login } }',
    variables: { n: 1 },
  });
});

test('createGitHubClient throws GraphQL error messages and REST non-2xx status/body', async () => {
  const graphqlClient = createGitHubClient({
    token: 'tok-123',
    fetchImpl: async () => fakeResponse(200, { errors: [{ message: 'Field does not exist' }, { message: 'Second failure' }] }),
  });
  await assert.rejects(() => graphqlClient.graphql('query { bad }'), /Field does not exist.*Second failure/);

  const restCalls = [];
  const restClient = createGitHubClient({
    token: 'tok-123',
    fetchImpl: async (url, init) => {
      restCalls.push({ url, init });
      return fakeResponse(422, 'validation failed');
    },
  });
  await assert.rejects(
    () => restClient.rest('POST', '/repos/acme/app/issues', { title: 'T' }),
    error => /422/.test(error.message) && /validation failed/.test(error.message),
  );
  assert.equal(restCalls[0].url, 'https://api.github.com/repos/acme/app/issues');
  assert.equal(restCalls[0].init.method, 'POST');
  assert.equal(restCalls[0].init.headers.Authorization, 'Bearer tok-123');
  assert.equal(restCalls[0].init.headers['Content-Type'], 'application/json');
  assert.equal(restCalls[0].init.headers['X-GitHub-Api-Version'], '2022-11-28');
  assert.deepEqual(JSON.parse(restCalls[0].init.body), { title: 'T' });
});

test('createGitHubClient REST returns parsed JSON on success', async () => {
  const calls = [];
  const client = createGitHubClient({
    token: 'tok-123',
    fetchImpl: async (url, init) => {
      calls.push({ url, init });
      return fakeResponse(201, { number: 41, node_id: 'I_41' });
    },
  });

  const created = await client.rest('POST', '/repos/acme/app/issues', { title: 'T' });

  assert.deepEqual(created, { number: 41, node_id: 'I_41' });
  assert.equal(calls[0].url, 'https://api.github.com/repos/acme/app/issues');
  assert.equal(calls[0].init.method, 'POST');
});

test('readGhAuth runs the gh token and repo commands and returns token and repo', () => {
  const calls = [];
  const auth = readGhAuth({
    execImpl: (command, args, options) => {
      calls.push({ command, args, options });
      if (args[0] === 'auth') return 'gho_token123\n';
      if (args[0] === 'repo') return 'acme/app\n';
      throw new Error(`Unexpected gh invocation: ${command} ${args.join(' ')}`);
    },
  });

  assert.deepEqual(auth, { token: 'gho_token123', repo: 'acme/app' });
  assert.deepEqual(
    calls.map(call => ({ command: call.command, args: call.args })),
    [
      { command: 'gh', args: ['auth', 'token'] },
      { command: 'gh', args: ['repo', 'view', '--json', 'nameWithOwner', '-q', '.nameWithOwner'] },
    ],
  );
});
