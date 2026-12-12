#!/usr/bin/env python3
"""Guard validation nf-test snapshots from staged deletion and from values that differ per machine or run."""

from __future__ import annotations

import os
import re
import subprocess
import sys
from pathlib import Path, PurePosixPath

# A snapshot holding one of these passes only on the machine or run that wrote it.
UNSTABLE = {
    "a home or temp directory": re.compile(r"(/home/|/Users/|/root/|/tmp/|/var/folders/)[\w.-]+"),
    "a task work directory": re.compile(r"\bwork/[0-9a-f]{2}/[0-9a-f]{30}"),
    "a Nextflow run name": re.compile(r"\[[a-z]+_[a-z]+\]"),
    "a task hash": re.compile(r"\[[0-9a-f]{2}/[0-9a-f]{6}\]"),
}


def unstable_values(root: Path = Path("validation")) -> list[str]:
    found = []
    for snapshot in sorted(root.rglob("*.snap")):
        for number, line in enumerate(snapshot.read_text().splitlines(), start=1):
            for what, pattern in UNSTABLE.items():
                if match := pattern.search(line):
                    found.append(f"{snapshot}:{number}: {what}: {match.group(0)}")
    return found


def staged_deleted_files() -> list[str]:
    result = subprocess.run(
        ["git", "diff", "--cached", "--name-only", "--diff-filter=D", "--", "validation/"],
        check=False,
        text=True,
        stdout=subprocess.PIPE,
        stderr=subprocess.PIPE,
    )
    if result.returncode != 0:
        print(result.stderr, file=sys.stderr, end="")
        raise SystemExit(result.returncode)
    return [line for line in result.stdout.splitlines() if line]


def is_validation_nf_test_snapshot(path: str) -> bool:
    p = PurePosixPath(path)
    return (
        len(p.parts) >= 2
        and p.parts[0] == "validation"
        and (path.endswith(".nf.test.snap") or path.endswith(".snap"))
    )


def main() -> int:
    unstable = unstable_values()
    if unstable:
        print(
            "Snapshots hold values that change per machine or run. Normalize them in the\n"
            ".nf.test file, for example with filterNextflowOutput(...), not in the .snap file:",
            file=sys.stderr,
        )
        print("\n".join(unstable), file=sys.stderr)
        return 1

    if os.environ.get("ALLOW_VALIDATION_SNAPSHOT_DELETE") == "1":
        return 0

    deleted_snapshots = [p for p in staged_deleted_files() if is_validation_nf_test_snapshot(p)]
    if not deleted_snapshots:
        return 0

    print(
        """Refusing to commit deleted validation nf-test snapshots.

These files are regression baselines for the validation harness. Agent-assisted
changes should update or regenerate snapshots intentionally, not silently remove
them and let nf-test recreate empty/unreviewed baselines later.

Deleted snapshots:""",
        file=sys.stderr,
    )
    for path in deleted_snapshots:
        print(path, file=sys.stderr)
    print(
        """
If this deletion is intentional, rerun the commit with:
  ALLOW_VALIDATION_SNAPSHOT_DELETE=1 git commit ...""",
        file=sys.stderr,
    )
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
