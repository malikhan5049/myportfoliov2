const MARKER_RE = /<!-- sdlc-sync:v1 scope=([a-z,-]+) id=([A-Za-z0-9._:#-]+) -->/;

export function slugify(text) {
  return String(text)
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 60)
    .replace(/-+$/, '');
}

export function deriveKey(scopes, title) {
  const sortedScopes = [...scopes].sort();
  return `${sortedScopes[0]}:${slugify(title)}`;
}

export function syncMarker({ key, scopes }) {
  const sortedScopes = [...scopes].sort();
  return `<!-- sdlc-sync:v1 scope=${sortedScopes.join(',')} id=${key} -->`;
}

export function parseMarker(body) {
  const match = MARKER_RE.exec(String(body));
  if (!match) {
    return null;
  }
  return { key: match[2], scopes: match[1].split(',') };
}

export function appendMarker(body, marker) {
  const trimmed = String(body).replace(/[\s]+$/, '');
  if (!trimmed) {
    return marker;
  }
  return `${trimmed}\n\n${marker}`;
}

const ANY_SYNC_MARKER_RE = /<!--\s*sdlc-sync[^>]*-->/g;

export function stripSyncMarkers(body) {
  return String(body)
    .replace(ANY_SYNC_MARKER_RE, '')
    .replace(/\n{3,}/g, '\n\n')
    .replace(/\s+$/, '');
}

export function formatScopeForTemplate(scope) {
  return scope === 'cross-cutting' ? 'cross-cutting / docs / infra' : scope;
}

export function renderPlanTaskBody({ planPath, planTask, sliceNumber }) {
  const link = `${planPath}#${planTask.anchor}`;
  return [
    `Parent slice: #${sliceNumber}`,
    '',
    `Plan: \`${planPath}\` — Task ${planTask.n}: ${planTask.title} ([${planTask.anchor}](${link}))`,
    '',
    'The linked plan is the source of truth for this task; keep the plan up to date as work progresses.',
  ].join('\n');
}
