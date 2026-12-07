#!/usr/bin/env python3
"""Keep the instructions for coding agents small, single-sourced and true.

AGENTS.md is loaded into every agent session, so each line costs context on every
task. A rule that a test, lint or hook can check belongs there instead: this hook
holds the files to a size budget and fails when they name something that is gone.
"""

from __future__ import annotations

import re
import subprocess
import sys
import tomllib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
# Raise a budget only with evidence that the added text changes what agents produce.
MAX_BYTES = {"AGENTS.md": 1200}
MAX_NESTED_BYTES = 1300
# Other tools' instruction files would be a second copy to keep in step.
OTHER_INSTRUCTION_FILES = (".cursorrules", ".cursor/rules", ".github/copilot-instructions.md", "GEMINI.md", ".windsurfrules")
CODE_SPAN = re.compile(r"`([^`\n]+)`")
# `docs/adr/` or `ARCHITECTURE.md`: a path into this repository, as opposed to an example file name
REPO_PATH = re.compile(r"^(\.?[\w-]+)(/[\w.@-]+)+/?$|^[A-Z_]+\.md$")


def tracked(*patterns: str) -> list[str]:
    out = subprocess.run(["git", "ls-files", "--", *patterns], cwd=ROOT, text=True, capture_output=True, check=True)
    return [line for line in out.stdout.splitlines() if (ROOT / line).exists()]


def mise_tasks() -> set[str]:
    tasks = set(tomllib.loads((ROOT / "mise.toml").read_text()).get("tasks", {}))
    return tasks | {p.stem for p in (ROOT / "mise-tasks").glob("*")}


def check_references(path: str, text: str) -> list[str]:
    errors = []
    tasks = mise_tasks()
    for span in CODE_SPAN.findall(text) + re.findall(r"^\s*(mise run [\w-]+)", text, re.M):
        if task := re.match(r"mise run ([\w:-]+)", span):
            if task.group(1) not in tasks:
                errors.append(f"{path}: `{span}` is not a task in mise.toml")
        elif REPO_PATH.match(span):
            bases = (ROOT, (ROOT / path).parent)
            in_repo = "/" not in span or any((base / span.split("/")[0]).is_dir() for base in bases)
            if in_repo and not any((base / span).exists() for base in bases):
                errors.append(f"{path}: `{span}` does not exist")
    return errors


def main() -> int:
    errors = []
    claude = ROOT / "CLAUDE.md"
    if claude.exists() and claude.read_text().strip() != "@AGENTS.md":
        errors.append("CLAUDE.md: must contain only `@AGENTS.md`, so every agent reads the same instructions")
    for other in OTHER_INSTRUCTION_FILES:
        if tracked(other):
            errors.append(f"{other}: put agent instructions in AGENTS.md, the one file every tool reads")
    for path in tracked("AGENTS.md", "**/AGENTS.md"):
        text = (ROOT / path).read_text()
        budget = MAX_BYTES.get(path, MAX_NESTED_BYTES)
        if len(text.encode()) > budget:
            errors.append(
                f"{path}: {len(text.encode())} bytes, over its {budget} byte budget. "
                "Turn a rule into a test, lint or hook, or delete one, before adding another"
            )
        errors += check_references(path, text)
    for path in tracked(".agents/skills/**/*.md"):
        errors += check_references(path, (ROOT / path).read_text())
    print("\n".join(errors), file=sys.stderr, end="\n" if errors else "")
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
