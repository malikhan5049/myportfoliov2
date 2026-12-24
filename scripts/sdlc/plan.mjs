export function githubHeadingAnchor(rawHeading) {
  return String(rawHeading)
    .replace(/^#+\s*/, '')
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9\s_-]/g, '')
    .trim()
    .replace(/\s+/g, '-');
}

export function parsePlanTasks(markdown) {
  const tasks = [];
  const seen = new Set();
  let inFence = false;
  const lines = String(markdown).split(/\r?\n/);
  for (const rawLine of lines) {
    const line = rawLine.replace(/\r$/, '');
    const trimmedStart = line.trimStart();
    if (trimmedStart.startsWith('```') || trimmedStart.startsWith('~~~')) {
      inFence = !inFence;
      continue;
    }
    if (inFence) {
      continue;
    }
    const match = /^### Task (\d+): (.+)$/.exec(line);
    if (!match) {
      continue;
    }
    const n = Number(match[1]);
    if (seen.has(n)) {
      throw new Error(`Duplicate task number: ${n}`);
    }
    seen.add(n);
    const title = match[2].trim();
    tasks.push({ n, title, heading: line, anchor: githubHeadingAnchor(line) });
  }
  return tasks;
}

export function planSlug(planPath) {
  const base = String(planPath).split(/[\\/]/).pop() ?? '';
  return base.replace(/\.md$/i, '');
}

export function planTaskKey(planPath, n) {
  return `${planSlug(planPath)}#task-${n}`;
}

export function planTaskLink(planPath, planTask) {
  return `${planPath}#${planTask.anchor}`;
}
