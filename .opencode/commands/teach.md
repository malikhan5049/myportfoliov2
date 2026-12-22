---
description: Toggle or inspect the user-global harness teaching mode state
---

Handle `/teach` with arguments: `$ARGUMENTS`

State file: `~/.config/opencode/harness-teaching.json`
(`%USERPROFILE%\.config\opencode\harness-teaching.json` on Windows). It contains
only `{ "enabled": true | false }`, lives outside git, and is shared across
worktrees and sessions. Missing, unreadable, malformed or non-boolean state means
OFF.

Trim the arguments and match case-insensitively:

- `on`: create the parent directory if needed and write `{ "enabled": true }`
  (JSON with newline) to the state file; report teaching mode is ON. Do not write
  other keys or data.
- `off`: create the parent directory if needed and write `{ "enabled": false }`;
  report teaching mode is OFF.
- `status` or empty/no arguments: only read the state file; report ON only when it
  parses as a JSON object with `"enabled": true`, otherwise report OFF (missing or
  malformed). Do not write.
- Any other argument or extra tokens (unknown): print
  `Usage: /teach on | off | status` and leave the state file unchanged. Never
  write for unknown arguments.

Never expose secrets, environment values, `.env` contents or unrelated files while
reading or writing state. Do not run git operations, alter approvals, commands or
evals, or write anything except the boolean state file for `on`/`off`.
