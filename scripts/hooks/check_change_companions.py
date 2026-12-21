#!/usr/bin/env python3
"""Check that a change to the plugin's code comes with its tests and changelog entry.

Usage: check_change_companions.py <base-ref>

Compares HEAD and any uncommitted or untracked files with their merge base on
<base-ref>, so a local run sees work that isn't committed yet. A pull request that changes
`src/main/` must also change a spec or a validation workflow, and `CHANGELOG.md`.
Label the pull request `no-changelog` when no user can notice the change.
"""

from __future__ import annotations

import os
import subprocess
import sys


def missing_companions(changed: list[str], skip_changelog: bool = False) -> list[str]:
    if not any(path.startswith("src/main/") for path in changed):
        return []
    missing = []
    if not any(path.startswith(("src/test/", "validation/")) for path in changed):
        missing.append("src/main/ changed without a spec in src/test/ or a workflow in validation/")
    if not skip_changelog and "CHANGELOG.md" not in changed:
        missing.append("src/main/ changed without a CHANGELOG.md entry (or the `no-changelog` label)")
    return missing


def changed_files(base: str, cwd: str | None = None) -> list[str]:
    """Files changed since the merge base with `base`, committed or not."""
    commands = (
        ["git", "diff", "--name-only", f"{base}...HEAD"],
        ["git", "diff", "--name-only", "HEAD"],
        ["git", "ls-files", "--others", "--exclude-standard"],
    )
    changed: set[str] = set()
    for command in commands:
        out = subprocess.run(command, cwd=cwd, text=True, capture_output=True, check=True)
        changed.update(out.stdout.splitlines())
    return sorted(changed)


def main(argv: list[str]) -> int:
    if len(argv) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    try:
        changed = changed_files(argv[1])
    except subprocess.CalledProcessError as error:
        print(error.stderr, file=sys.stderr, end="")
        return error.returncode
    labels = os.environ.get("PR_LABELS", "").split(",")
    missing = missing_companions(changed, skip_changelog="no-changelog" in labels)
    for line in missing:
        print(line, file=sys.stderr)
    return 1 if missing else 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv))
