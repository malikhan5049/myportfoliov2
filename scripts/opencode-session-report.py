#!/usr/bin/env python3
"""Generate the per-run OpenCode harness report for GitHub Actions.

The workflow saves snapshots of the installed plugins and router agents plus the
raw `opencode run --format json` events. This script combines those snapshots
with the OpenCode SQLite session store so each workflow run reports:

- which harness plugins were active (Superpowers, model router, vision router)
- the effective router preset/budget mode and whether tier agents match it
- each root/subagent slice: agent, model, router dispatch header, read budget,
  Superpowers bootstrap status, and skills invoked
- every available harness skill: ran or not, and the reason when not

It is read-only and uses only the Python standard library.
"""

from __future__ import annotations

import argparse
import glob
import json
import os
import re
import sqlite3
import sys
from pathlib import Path


def strip_jsonc(text: str) -> str:
    """Remove // and /* */ comments outside strings and trailing commas."""
    out = []
    i = 0
    in_string = False
    escaped = False
    while i < len(text):
        ch = text[i]
        if in_string:
            out.append(ch)
            if escaped:
                escaped = False
            elif ch == "\\":
                escaped = True
            elif ch == '"':
                in_string = False
            i += 1
            continue
        if ch == '"':
            in_string = True
            out.append(ch)
            i += 1
            continue
        if ch == "/" and i + 1 < len(text) and text[i + 1] == "/":
            while i < len(text) and text[i] not in "\r\n":
                i += 1
            continue
        if ch == "/" and i + 1 < len(text) and text[i + 1] == "*":
            i += 2
            while i + 1 < len(text) and not (text[i] == "*" and text[i + 1] == "/"):
                i += 1
            i += 2
            continue
        out.append(ch)
        i += 1
    cleaned = "".join(out)
    cleaned = re.sub(r",(\s*[}\]])", r"\1", cleaned)
    return cleaned


def load_jsonc(path: Path):
    return json.loads(strip_jsonc(path.read_text(encoding="utf-8")))


def parse_frontmatter(path: Path) -> dict:
    text = path.read_text(encoding="utf-8", errors="replace")
    match = re.match(r"^---\r?\n([\s\S]*?)\r?\n---\r?\n?", text)
    if not match:
        return {}
    result = {}
    last_key = None
    for raw_line in match.group(1).split("\n"):
        line = raw_line.rstrip("\r")
        colon = line.find(":")
        if colon > 0 and not line[:1].isspace():
            key = line[:colon].strip()
            value = line[colon + 1 :].strip()
            result[key] = value
            last_key = key
        elif last_key and line.strip():
            result[last_key] = f"{result[last_key]} {line.strip()}".strip()
    return result


def collect_skills(repo: Path) -> dict:
    skills = {}
    project_dir = repo / ".opencode" / "skills"
    if project_dir.is_dir():
        for skill_md in sorted(project_dir.glob("*/SKILL.md")):
            meta = parse_frontmatter(skill_md)
            skill_id = skill_md.parent.name
            skills[skill_id] = {
                "source": "project",
                "description": meta.get("description", ""),
            }

    patterns = [
        os.path.expanduser("~/.cache/opencode/npm/*/*/node_modules/superpowers/skills"),
        os.path.expanduser("~/.cache/opencode/packages/*/*/node_modules/superpowers/skills"),
        os.path.expanduser("~/.cache/opencode/npm/*/node_modules/superpowers/skills"),
    ]
    roots = []
    for pattern in patterns:
        roots.extend(glob.glob(pattern))
    for root in sorted(set(roots)):
        root_path = Path(root)
        if not root_path.is_dir():
            continue
        for skill_md in sorted(root_path.glob("*/SKILL.md")):
            skill_id = skill_md.parent.name
            if skill_id in skills:
                continue
            meta = parse_frontmatter(skill_md)
            skills[skill_id] = {
                "source": "superpowers",
                "description": meta.get("description", ""),
            }
    return skills


def parse_plugins(path: Path) -> dict:
    plugins = {}
    if not path.is_file():
        return plugins
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if not line or line.startswith("ID ") or line.startswith("→"):
            continue
        parts = line.split(None, 2)
        if len(parts) < 3:
            continue
        plugin_id, version, source = parts
        if not re.match(r"^[A-Za-z0-9_.-]+$", plugin_id):
            continue
        plugins[plugin_id] = {"version": version, "source": source}
    return plugins


def parse_agents(path: Path) -> dict:
    if not path.is_file():
        return {}
    raw = path.read_text(encoding="utf-8", errors="replace")
    try:
        data = json.loads(raw)
    except Exception:
        start = raw.find("[")
        end = raw.rfind("]")
        if start == -1 or end == -1:
            return {}
        try:
            data = json.loads(raw[start : end + 1])
        except Exception:
            return {}
    if not isinstance(data, list):
        return {}
    return {a.get("id"): a for a in data if isinstance(a, dict) and a.get("id")}


def parse_model(value) -> dict:
    if isinstance(value, str):
        try:
            value = json.loads(value)
        except Exception:
            value = {"id": value}
    if not isinstance(value, dict):
        return {}
    return value


def format_model(model) -> str:
    model = parse_model(model)
    provider = model.get("providerID") or model.get("provider")
    model_id = model.get("id") or model.get("modelID") or model.get("model")
    variant = model.get("variant")
    if provider and model_id:
        text = f"{provider}/{model_id}"
    else:
        text = str(model_id or provider or "?")
    if variant and variant not in ("default", "none"):
        text += f"#{variant}"
    return text


def model_matches(expected_model: str | None, expected_variant: str | None, actual) -> bool:
    if not expected_model:
        return False
    actual = parse_model(actual)
    if "/" in expected_model:
        provider, model_id = expected_model.split("/", 1)
    else:
        provider, model_id = None, expected_model
    if actual.get("providerID") != provider or actual.get("id") != model_id:
        return False
    actual_variant = actual.get("variant")
    if actual_variant == "default":
        actual_variant = None
    if expected_variant in (None, "default"):
        return actual_variant in (None, "default")
    return actual_variant == expected_variant


def parse_raw_events(path: Path) -> dict:
    result = {"root_ids": [], "tool_calls": [], "skill_calls": [], "texts": []}
    if not path.is_file():
        return result
    seen_roots = set()
    for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
        line = line.strip()
        if not line:
            continue
        try:
            obj = json.loads(line)
        except Exception:
            continue
        session_id = obj.get("sessionID")
        if session_id and session_id not in seen_roots:
            seen_roots.add(session_id)
            result["root_ids"].append(session_id)
        part = obj.get("part") or {}
        if obj.get("type") == "tool_use" or part.get("type") == "tool":
            tool = part.get("tool") or part.get("name")
            state = part.get("state") or {}
            tool_input = state.get("input") or {}
            result["tool_calls"].append(
                {"sessionID": session_id, "tool": tool, "input": tool_input}
            )
            if tool == "skill":
                skill_id = tool_input.get("id") or tool_input.get("name")
                if skill_id:
                    result["skill_calls"].append(
                        {"sessionID": session_id, "skill": skill_id}
                    )
        elif obj.get("type") == "text":
            text = part.get("text")
            if text:
                result["texts"].append({"sessionID": session_id, "text": text})
    return result


def load_sessions(db_path: Path, root_id: str | None, started_at: int | None, repo: Path) -> list:
    if not db_path.is_file():
        return []
    conn = sqlite3.connect(f"file:{db_path}?mode=ro", uri=True)
    conn.row_factory = sqlite3.Row

    tables = {
        row[0]
        for row in conn.execute("select name from sqlite_master where type='table'")
    }
    session_table = "session_v2" if "session_v2" in tables else "session"
    if session_table not in tables:
        conn.close()
        return []

    root_row = None
    if root_id:
        root_row = conn.execute(
            f"select * from {session_table} where id=?", (root_id,)
        ).fetchone()
    if root_row is None and started_at:
        directory_needle = str(repo)
        rows = conn.execute(
            f"select * from {session_table} where parent_id is null order by time_created desc limit 20"
        ).fetchall()
        for row in rows:
            directory = (row["directory"] or "").replace("\\", "/").rstrip("/")
            if directory_needle.replace("\\", "/").rstrip("/") in directory or directory in directory_needle.replace("\\", "/"):
                if int(row["time_created"] or 0) >= started_at - 15_000:
                    root_row = row
                    break
    if root_row is None:
        conn.close()
        return []

    rows = []

    def walk(row):
        rows.append(row)
        children = conn.execute(
            f"select * from {session_table} where parent_id=? order by time_created",
            (row["id"],),
        ).fetchall()
        for child in children:
            walk(child)

    walk(root_row)

    sessions = []
    for row in rows:
        sid = row["id"]
        messages = []
        try:
            messages = conn.execute(
                "select type, data from session_message where session_id=? order by seq",
                (sid,),
            ).fetchall()
        except Exception:
            pass
        parts = []
        try:
            parts = conn.execute(
                "select type, data from session_part where session_id=? order by ordinal",
                (sid,),
            ).fetchall()
        except Exception:
            pass

        user_texts = []
        idle_outcome = None
        assistant_count = 0
        for msg in messages:
            try:
                data = json.loads(msg["data"])
            except Exception:
                continue
            if msg["type"] == "user":
                text = data.get("text")
                if text:
                    user_texts.append(text)
            elif msg["type"] == "assistant":
                assistant_count += 1
            elif msg["type"] == "idle":
                idle_outcome = data.get("outcome") or idle_outcome

        tools = []
        skills = []
        for part in parts:
            try:
                data = json.loads(part["data"])
            except Exception:
                continue
            if data.get("type") != "tool":
                continue
            name = data.get("name")
            state = data.get("state") or {}
            tool_input = state.get("input") or {}
            tools.append({"name": name, "input": tool_input, "status": state.get("status")})
            if name == "skill":
                skill_id = tool_input.get("id") or tool_input.get("name")
                if not skill_id:
                    output = state.get("output") or ""
                    match = re.search(r'<skill_content name="([^"]+)"', output)
                    if match:
                        skill_id = match.group(1)
                if skill_id:
                    skills.append(skill_id)

        row_dict = dict(row)
        row_dict["_user_texts"] = user_texts
        row_dict["_idle_outcome"] = idle_outcome
        row_dict["_assistant_count"] = assistant_count
        row_dict["_tools"] = tools
        row_dict["_skills"] = skills
        sessions.append(row_dict)

    conn.close()
    return sessions


def expected_tier(preset: dict, tier: str | None):
    if not preset or not tier:
        return None
    entry = preset.get(tier)
    if not isinstance(entry, dict):
        return None
    return entry


def skill_not_run_reason(skill_id: str, source: str, any_sdlc: bool, session_count: int) -> str:
    if session_count == 0:
        return "No OpenCode session was started in this run."
    if skill_id == "plan-retrospectives":
        return "Opt-in only; the workflow prompt did not explicitly ask for a retrospective, post-mortem or lessons record."
    if skill_id == "plan-retrospective":
        return "Opt-in only; the workflow prompt did not explicitly ask for a retrospective, post-mortem or lessons record."
    if skill_id == "harness-teaching":
        return "Local opt-in harness-teaching state is not present in GitHub Actions."
    if skill_id == "using-superpowers":
        return "Not invoked via the skill tool; it is injected automatically as the session bootstrap by the Superpowers plugin."
    if skill_id == "sdlc-intake":
        return "The model did not call the skill tool for SDLC intake in this run."
    if skill_id.startswith("sdlc-"):
        if any_sdlc:
            return "An SDLC skill ran, but this phase skill was not needed or not invoked for this task."
        return "No SDLC workflow was started by the model in this run."
    if skill_id == "brainstorming":
        return "Not invoked; this run's prompt did not start a design or brainstorming workflow."
    if skill_id == "router-tune":
        return "Not invoked; router tuning/comparison was not requested and is not run by CI."
    if skill_id.startswith("jhipster-"):
        return "Not invoked; this run did not involve JHipster entity generation or docs."
    if source == "superpowers":
        return "Not invoked; no explicit instruction or matching trigger for this skill in the workflow prompt."
    return "Not invoked; the task did not trigger this project skill (no skill tool call recorded)."


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--report-dir", required=True)
    parser.add_argument("--repo", required=True)
    parser.add_argument("--db", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    report_dir = Path(args.report_dir)
    repo = Path(args.repo)
    db_path = Path(args.db)
    out_path = Path(args.out)

    meta = {}
    meta_path = report_dir / "meta.json"
    if meta_path.is_file():
        try:
            meta = json.loads(meta_path.read_text(encoding="utf-8"))
        except Exception:
            meta = {}

    version = ""
    version_path = report_dir / "version.txt"
    if version_path.is_file():
        version = version_path.read_text(encoding="utf-8", errors="replace").strip()

    override_path = report_dir / "opencode-model-router.overrides.jsonc"
    if not override_path.is_file():
        override_path = repo / ".opencode" / "opencode-model-router.overrides.jsonc"
    override_error = None
    override = {}
    try:
        override = load_jsonc(override_path)
    except Exception as exc:
        override_error = str(exc)

    configured_preset = override.get("activePreset")
    configured_mode = override.get("activeMode") or "normal"
    presets = override.get("presets") or {}
    tier_caps = override.get("tierCaps") or {}
    rules = override.get("rules") or []
    enforcement = (override.get("enforcement") or {}).get("mode", "?")
    preset = presets.get(configured_preset) if isinstance(presets, dict) else None

    state_path = Path.home() / ".config" / "opencode" / "opencode-model-router.state.json"
    state = {}
    state_before = {}
    state_after_file = report_dir / "state-after.json"
    state_before_file = report_dir / "state-before.json"
    if state_after_file.is_file():
        try:
            state = json.loads(state_after_file.read_text(encoding="utf-8") or "{}")
        except Exception:
            state = {}
    elif state_path.is_file():
        try:
            state = json.loads(state_path.read_text(encoding="utf-8"))
        except Exception:
            state = {}
    if state_before_file.is_file():
        try:
            state_before = json.loads(state_before_file.read_text(encoding="utf-8") or "{}")
        except Exception:
            state_before = {}
    selected_preset = state.get("activePreset")
    selected_mode = state.get("activeMode")
    effective_preset = selected_preset or configured_preset
    effective_mode = selected_mode or configured_mode
    effective_preset_def = presets.get(effective_preset) if isinstance(presets, dict) else None
    allowed_modes = {"normal", "budget", "quality", "deep"}
    selection_valid = (
        bool(selected_preset)
        and bool(selected_mode)
        and selected_preset in presets
        and selected_mode in allowed_modes
    )
    selection_reasons = []
    if not selected_preset or not selected_mode:
        selection_reasons.append("agent did not record activePreset/activeMode in the router state file")
    else:
        if selected_preset not in presets:
            selection_reasons.append(f"selected preset `{selected_preset}` is not defined in the override")
        if selected_mode not in allowed_modes:
            selection_reasons.append(f"selected mode `{selected_mode}` is not one of {sorted(allowed_modes)}")

    plugins = parse_plugins(report_dir / "plugins.txt")
    agents = parse_agents(report_dir / "agents-after.json")
    if not agents:
        agents = parse_agents(report_dir / "agents.json")

    project_config = {}
    project_config_path = report_dir / "opencode.jsonc"
    if not project_config_path.is_file():
        project_config_path = repo / "opencode.jsonc"
    try:
        project_config = load_jsonc(project_config_path)
    except Exception:
        project_config = {}
    project_model = project_config.get("model")

    ci_overlay = {}
    ci_overlay_path = report_dir / "ci-overlay.json"
    if ci_overlay_path.is_file():
        try:
            ci_overlay = json.loads(ci_overlay_path.read_text(encoding="utf-8") or "{}")
        except Exception:
            ci_overlay = {}

    expected_plugins = {}
    effective_plugin_specs = list(project_config.get("plugins") or []) + list(ci_overlay.get("plugins") or [])
    for spec in effective_plugin_specs:
        if isinstance(spec, str):
            spec_text = spec
        elif isinstance(spec, dict):
            spec_text = spec.get("package") or ""
        else:
            continue
        if not spec_text:
            continue
        plugin_id = spec_text.split("@", 1)[0]
        expected_plugins[plugin_id] = spec_text

    skills = collect_skills(repo)
    superpowers_plugin = plugins.get("superpowers")
    router_plugin = plugins.get("opencode-model-router")
    vision_plugin = plugins.get("opencode-vision-router")
    superpowers_skills = [sid for sid, info in skills.items() if info.get("source") == "superpowers"]

    def plugin_source_ok(plugin_id: str, plugin: dict | None) -> bool:
        if not plugin:
            return False
        expected = expected_plugins.get(plugin_id)
        return not expected or plugin.get("source") == expected

    superpowers_ok = (
        bool(superpowers_plugin)
        and plugin_source_ok("superpowers", superpowers_plugin)
        and "using-superpowers" in skills
    )
    router_ok = (
        bool(router_plugin)
        and plugin_source_ok("opencode-model-router", router_plugin)
        and bool(override)
        and override_error is None
    )
    vision_ok = bool(vision_plugin) and plugin_source_ok("opencode-vision-router", vision_plugin)

    agent_checks = {}
    for tier in ("fast", "medium", "heavy"):
        expected = expected_tier(effective_preset_def, tier)
        actual_agent = agents.get(tier)
        actual_model = actual_agent.get("model") if actual_agent else None
        expected_model = expected.get("model") if expected else None
        expected_variant = expected.get("variant") if expected else None
        ok = bool(expected) and model_matches(expected_model, expected_variant, actual_model)
        agent_checks[tier] = {
            "expected": None
            if not expected
            else format_model(
                {
                    "providerID": (expected_model or "").split("/", 1)[0] if "/" in (expected_model or "") else None,
                    "id": (expected_model or "").split("/", 1)[1] if "/" in (expected_model or "") else expected_model,
                    "variant": expected_variant,
                }
            ),
            "actual": format_model(actual_model) if actual_model else "missing",
            "ok": ok,
        }
    router_agents_match = all(entry["ok"] for entry in agent_checks.values())

    raw = parse_raw_events(report_dir / "raw-events.jsonl")
    root_id = raw["root_ids"][0] if raw["root_ids"] else meta.get("root_session_id")
    started_at = meta.get("started_at")
    try:
        started_at_int = int(started_at) if started_at not in (None, "") else None
    except Exception:
        started_at_int = None

    sessions = load_sessions(db_path, root_id, started_at_int, repo)
    if not sessions and meta.get("root_session_id"):
        sessions = load_sessions(db_path, meta.get("root_session_id"), None, repo)

    session_by_id = {s["id"]: s for s in sessions}
    root_session = sessions[0] if sessions else None

    invoked_by_skill = {}
    all_skill_invocations = []
    for session in sessions:
        label = "root" if session is root_session else f"subagent:{session.get('agent') or 'unknown'}"
        for skill_id in session.get("_skills", []):
            invoked_by_skill.setdefault(skill_id, set()).add(f"{label} ({session['id'][-6:]})")
            all_skill_invocations.append({"skill": skill_id, "session": session["id"]})
    # Include raw-event skill calls if DB parts were unavailable for the root session.
    if root_session is None:
        for call in raw.get("skill_calls", []):
            invoked_by_skill.setdefault(call["skill"], set()).add("root (raw events)")
    elif not root_session.get("_skills") and raw.get("skill_calls"):
        for call in raw.get("skill_calls", []):
            if call.get("sessionID") == root_session["id"]:
                invoked_by_skill.setdefault(call["skill"], set()).add(f"root ({root_session['id'][-6:]})")

    any_sdlc = any(sid.startswith("sdlc-") for sid in invoked_by_skill)

    # Build per-slice rows.
    slices = []
    for idx, session in enumerate(sessions):
        sid = session["id"]
        is_root = idx == 0
        agent = session.get("agent") or ("build" if is_root else "?")
        model = parse_model(session.get("model"))
        model_text = format_model(model)
        user_text = "\n".join(session.get("_user_texts") or [])
        header_agent = None
        header_cap = None
        header_budget = None
        match = re.search(r"\[router\] You are @([A-Za-z0-9_-]+)", user_text)
        if match:
            header_agent = match.group(1)
        match = re.search(r"CAP:([A-Za-z0-9]+)", user_text)
        if match:
            header_cap = match.group(1)
        match = re.search(r"Read-only budget: ([^\n]+)", user_text)
        if match:
            header_budget = match.group(1).strip()

        skills_run = sorted(set(session.get("_skills") or []))
        tool_names = [t.get("name") for t in session.get("_tools", []) if t.get("name")]
        tool_summary = ", ".join(f"{name}×{tool_names.count(name)}" for name in sorted(set(tool_names))) or "none"

        if is_root:
            root_model_ok = model_matches(project_model, None, model) if project_model else True
            reasons = []
            if not selection_valid:
                reasons.append(
                    "task-start budget/preset auto-selection invalid: "
                    + ("; ".join(selection_reasons) if selection_reasons else "state file missing")
                )
            if not router_plugin:
                reasons.append("model-router plugin not loaded")
            if override_error:
                reasons.append(f"override parse error: {override_error}")
            if not router_agents_match:
                bad = [f"{t}={agent_checks[t]['actual']} (expected {agent_checks[t]['expected']})" for t in agent_checks if not agent_checks[t]["ok"]]
                reasons.append("tier agents mismatch: " + "; ".join(bad))
            if not root_model_ok:
                reasons.append(f"root model {model_text} does not match project config {project_model}")
            preset_verdict = "PASS" if not reasons else "FAIL: " + "; ".join(reasons)
            selection_source = "task-start auto-selection" if selected_preset or selected_mode else "fallback defaults (no state selection)"
            preset_notes = f"root orchestrator; active mode `{effective_mode}`, preset `{effective_preset}` ({selection_source})"
            if superpowers_ok:
                superpowers_status = f"Yes — Superpowers plugin active and bootstrap skill registered ({len(superpowers_skills)} Superpowers skills loaded)"
            else:
                superpowers_status = "No — Superpowers plugin/bootstrap skill not both active"
            if router_ok and router_agents_match:
                router_status = f"Yes — override loaded ({len(rules)} rules, enforcement `{enforcement}`); tier agents match preset `{effective_preset}`"
            else:
                router_status = "No — router plugin/override/agents check failed"
            dispatch_note = "root orchestrator (no tier CAP)"
            cap_note = "n/a"
        else:
            expected = expected_tier(effective_preset_def, agent)
            expected_model = expected.get("model") if expected else None
            expected_variant = expected.get("variant") if expected else None
            model_ok = model_matches(expected_model, expected_variant, model)
            expected_cap = tier_caps.get(agent) if isinstance(tier_caps, dict) else None
            cap_ok = False
            cap_rule = f"tierCaps.{agent}={expected_cap}"
            if expected_cap is None and header_cap in (None, "none"):
                cap_ok = True
            elif expected_cap is not None and header_cap is not None and str(expected_cap) == str(header_cap):
                cap_ok = True
            elif header_cap == "none" and effective_mode == "quality":
                cap_ok = True
                cap_rule = f"quality mode allows CAP:none (baseline {expected_cap})"
            elif header_cap == "none" and effective_mode == "deep" and agent == "heavy":
                cap_ok = True
                cap_rule = f"deep mode allows CAP:none for @heavy (baseline {expected_cap})"
            reasons = []
            if not selection_valid:
                reasons.append(
                    "task-start budget/preset auto-selection invalid: "
                    + ("; ".join(selection_reasons) if selection_reasons else "state file missing")
                )
            if not header_agent:
                reasons.append("router dispatch header missing from child prompt")
            elif header_agent != agent:
                reasons.append(f"dispatch header agent @{header_agent} differs from session agent {agent}")
            if not expected:
                reasons.append(f"tier `{agent}` not defined in preset `{effective_preset}`")
            if not model_ok:
                reasons.append(f"model {model_text} does not match `{effective_preset}.{agent}` expected {expected_model}{('#' + expected_variant) if expected_variant else ''}")
            if not cap_ok:
                reasons.append(f"read budget CAP:{header_cap} does not match {cap_rule}")
            preset_verdict = "PASS" if not reasons else "FAIL: " + "; ".join(reasons)
            preset_notes = f"tier `{agent}` in mode `{effective_mode}`; CAP:{header_cap or 'missing'} vs {cap_rule}"
            superpowers_status = "No (by design) — subagent child session; Superpowers bootstrap is intentionally skipped for child sessions, skills remain available"
            router_status = (
                f"Yes — dispatch header `[router] You are @{header_agent}` present and CAP:{header_cap} matches preset `{effective_preset}` ({effective_mode} mode)"
                if header_agent and cap_ok
                else "No — router dispatch header/CAP check failed"
            )
            dispatch_note = f"@{header_agent}" if header_agent else "missing"
            cap_note = f"CAP:{header_cap}" if header_cap else "missing"
        slices.append(
            {
                "is_root": is_root,
                "id": sid,
                "title": session.get("title") or "",
                "agent": agent,
                "model": model_text,
                "outcome": session.get("_idle_outcome") or "unknown",
                "tokens": f"in={session.get('tokens_input') or 0}, out={session.get('tokens_output') or 0}, reasoning={session.get('tokens_reasoning') or 0}",
                "preset_verdict": preset_verdict,
                "preset_notes": preset_notes,
                "superpowers": superpowers_status,
                "router": router_status,
                "dispatch": dispatch_note,
                "cap": cap_note,
                "skills": ", ".join(skills_run) if skills_run else "none",
                "tools": tool_summary,
                "header_cap": header_cap,
            }
        )

    # Skill table rows.
    skill_rows = []
    for skill_id in sorted(skills.keys(), key=lambda x: (skills[x]["source"] != "project", x)):
        source = skills[skill_id]["source"]
        if skill_id in invoked_by_skill:
            ran = "Yes"
            where = ", ".join(sorted(invoked_by_skill[skill_id]))
            reason = "Invoked via the skill tool."
        elif skill_id == "using-superpowers" and superpowers_ok:
            ran = "Yes (bootstrap)"
            where = "root" if root_session else "—"
            reason = "Injected automatically as the root session bootstrap by the Superpowers plugin; not invoked via the skill tool by design."
        else:
            ran = "No"
            where = "—"
            reason = skill_not_run_reason(skill_id, source, any_sdlc, len(sessions))
        skill_rows.append(
            {"skill": skill_id, "source": source, "ran": ran, "where": where, "reason": reason}
        )

    lines = []
    lines.append("# OpenCode workflow harness report")
    lines.append("")
    lines.append(f"- **Run:** [{meta.get('run_id') or os.environ.get('RUN_ID', '?')}]({meta.get('run_url') or os.environ.get('RUN_URL', '')})")
    lines.append(f"- **Event:** `{meta.get('event') or '?'}`")
    lines.append(f"- **Repository:** `{meta.get('repository') or os.environ.get('REPO', '?')}`")
    lines.append(f"- **Branch:** `{meta.get('branch') or '?'}`")
    if meta.get("target"):
        lines.append(f"- **Target:** `{meta.get('target')}` ({'PR' if meta.get('target_is_pr') == 'true' else 'issue'})")
    if meta.get("pr_url"):
        lines.append(f"- **Pull request:** {meta.get('pr_url')}")
    if meta.get("status_line"):
        lines.append(f"- **Result:** {meta.get('status_line')}")
    if version:
        lines.append(f"- **OpenCode:** `{version}`")
    lines.append("")

    lines.append("## Harness configuration")
    lines.append("")
    lines.append("| Harness slice | Expected | Loaded / effective | Verdict |")
    lines.append("| --- | --- | --- | --- |")
    lines.append(
        f"| Superpowers plugin | `{expected_plugins.get('superpowers', 'superpowers')}` active; `using-superpowers` bootstrap skill registered | "
        + (
            f"active `{superpowers_plugin.get('source')}` (version `{superpowers_plugin.get('version')}`), {len(superpowers_skills)} Superpowers skills loaded"
            if superpowers_plugin
            else "not loaded by `opencode plugin list`"
        )
        + f" | {'PASS' if superpowers_ok else 'FAIL'} |"
    )
    lines.append(
        f"| Model router plugin | `{expected_plugins.get('opencode-model-router', 'opencode-model-router')}` active; project override loaded | "
        + (
            f"active `{router_plugin.get('source')}` (version `{router_plugin.get('version')}`); override parsed (fallback activePreset `{configured_preset}`, activeMode `{configured_mode}`, {len(rules)} rules, enforcement `{enforcement}`)"
            if router_plugin
            else "not loaded by `opencode plugin list`"
        )
        + f" | {'PASS' if router_ok else 'FAIL'} |"
    )
    lines.append(
        "| Task-start budget/preset auto-selection | agent analyzes task, selects recommended mode/preset from AGENTS.md and writes the router state file | "
        + (
            f"selected `activeMode={selected_mode}`, `activePreset={selected_preset}`"
            if selected_preset or selected_mode
            else "no task-selected state file recorded during this run (fallback defaults in use)"
        )
        + f" | {'PASS' if selection_valid else 'FAIL: ' + '; '.join(selection_reasons)} |"
    )
    lines.append(
        f"| Vision router plugin | `{expected_plugins.get('opencode-vision-router', 'opencode-vision-router')}` active | "
        + (
            f"active `{vision_plugin.get('source')}` (version `{vision_plugin.get('version')}`)"
            if vision_plugin
            else "not loaded by `opencode plugin list`"
        )
        + f" | {'PASS' if vision_ok else 'FAIL'} |"
    )
    for tier in ("fast", "medium", "heavy"):
        check = agent_checks[tier]
        lines.append(
            f"| Router tier `{tier}` | `{check['expected'] or 'missing from preset'}` | `{check['actual']}` | {'PASS' if check['ok'] else 'FAIL'} |"
        )
    lines.append("")
    if state_before:
        lines.append(
            f"Router state before run: `activePreset={state_before.get('activePreset')}`, `activeMode={state_before.get('activeMode')}`."
        )
    else:
        lines.append("Router state before run: none (the task-start gate must write the selection state file).")
    if state:
        lines.append(
            f"Router state after run: `activePreset={state.get('activePreset')}`, `activeMode={state.get('activeMode')}`."
        )
    else:
        lines.append("Router state after run: none; fallback override values were used.")
    lines.append(f"Project config root model: `{project_model or 'missing'}`.")
    overlay_plugins = [spec.get("package") if isinstance(spec, dict) else spec for spec in (ci_overlay.get("plugins") or [])]
    overlay_permissions = ci_overlay.get("permissions") or []
    lines.append(
        "CI-only config overlay (`OPENCODE_CONFIG_CONTENT`, not committed to the repository): "
        + (f"plugins {', '.join(f'`{p}`' for p in overlay_plugins)}" if overlay_plugins else "no plugins")
        + f"; {len(overlay_permissions)} permission rule(s) (router state-file edit allow)."
    )
    lines.append(f"Override fallback defaults (not the task selection): `activePreset={configured_preset}`, `activeMode={configured_mode}`.")
    lines.append("")

    lines.append("## Session slices")
    lines.append("")
    if not slices:
        lines.append("No OpenCode session was recorded for this run.")
        lines.append("")
    else:
        lines.append("| Slice | Session | Agent | Model | Outcome | Tokens | Dispatch / CAP | Budget & preset verdict | Superpowers at start | Router override used | Skills invoked | Tools |")
        lines.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |")
        for row in slices:
            label = "root orchestrator" if row["is_root"] else "subagent slice"
            title = row["title"].replace("|", "\\|")
            lines.append(
                "| "
                + " | ".join(
                    [
                        f"{label}: {title}",
                        f"`{row['id']}`",
                        f"`{row['agent']}`",
                        f"`{row['model']}`",
                        row["outcome"],
                        row["tokens"],
                        f"{row['dispatch']} / {row['cap']}",
                        row["preset_verdict"],
                        row["superpowers"],
                        row["router"],
                        row["skills"],
                        row["tools"],
                    ]
                )
                + " |"
            )
        lines.append("")
        for row in slices:
            lines.append(f"- `{row['id']}` — {row['preset_notes']}.")
        lines.append("")

    lines.append("## Skills")
    lines.append("")
    if not skill_rows:
        lines.append("No harness skills were discovered.")
    else:
        lines.append("| Skill | Source | Ran in session? | Slice(s) | Reason if not run |")
        lines.append("| --- | --- | --- | --- | --- |")
        for row in skill_rows:
            lines.append(
                f"| `{row['skill']}` | {row['source']} | {row['ran']} | {row['where']} | {row['reason']} |"
            )
    lines.append("")

    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text("\n".join(lines), encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
