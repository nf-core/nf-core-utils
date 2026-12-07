#!/usr/bin/env python3
"""Prepare or check the files that name a release version.

    prepare_release.py prepare 0.8.0 [--date YYYY-MM-DD]
    prepare_release.py check 0.8.0

`prepare` sets `version` in build.gradle, moves every `nf-core-utils@<version>`
plugin pin under validation/ to the new version, turns the changelog's
Unreleased section into a dated release section and updates the compare links.
It then runs `check`.

`check` is what release.yml runs before it publishes: build.gradle, every
validation pin and a dated changelog section with at least one entry must agree
on the version. It reads files only; it never tags or publishes.
"""

from __future__ import annotations

import argparse
import datetime as dt
import os
import re
import sys
from pathlib import Path

REPO = "https://github.com/nf-core/nf-core-utils"
STABLE = re.compile(r"^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$")
GRADLE_VERSION = re.compile(r"^version = '([^']*)'$", re.M)
PIN = re.compile(r"nf-core-utils@([0-9][0-9A-Za-z.+-]*)")
PIN_SUFFIXES = {".config", ".sh", ".nf"}
SKIP_DIRS = {".nf-test", ".nextflow", "work", "results"}
RELEASE_HEADING = re.compile(r"^## \[(\d+\.\d+\.\d+)\] - \d{4}-\d{2}-\d{2}$", re.M)


class ReleaseError(Exception):
    pass


def parse(version: str) -> tuple[int, int, int]:
    match = STABLE.match(version)
    if not match:
        raise ReleaseError(f"expected a stable version such as 0.8.0, got {version!r}")
    return tuple(int(part) for part in match.groups())


def pin_files(root: Path) -> list[Path]:
    files = []
    for dirpath, dirnames, filenames in os.walk(root / "validation"):
        dirnames[:] = sorted(d for d in dirnames if d not in SKIP_DIRS)
        for name in sorted(filenames):
            path = Path(dirpath) / name
            if path.suffix in PIN_SUFFIXES and PIN.search(path.read_text()):
                files.append(path)
    return files


def released_versions(changelog: str) -> list[str]:
    return RELEASE_HEADING.findall(changelog)


def section(changelog: str, heading: str) -> str:
    start = changelog.index(heading) + len(heading)
    end = changelog.find("\n## ", start)
    return changelog[start:] if end == -1 else changelog[start:end]


def check(root: Path, version: str) -> list[str]:
    parse(version)
    errors = []

    gradle = GRADLE_VERSION.findall((root / "build.gradle").read_text())
    if gradle != [version]:
        errors.append(f"build.gradle: expected version = '{version}', found {gradle}")

    files = pin_files(root)
    if not files:
        errors.append("validation/: found no nf-core-utils@<version> plugin pins")
    for path in files:
        for pinned in sorted(set(PIN.findall(path.read_text())) - {version}):
            errors.append(f"{path.relative_to(root)}: pins nf-core-utils@{pinned}, expected {version}")

    changelog = (root / "CHANGELOG.md").read_text()
    match = re.search(rf"^## \[{re.escape(version)}\] - \d{{4}}-\d{{2}}-\d{{2}}$", changelog, re.M)
    if not match:
        errors.append(f"CHANGELOG.md: add a dated section, ## [{version}] - YYYY-MM-DD")
    elif not re.search(r"^- ", section(changelog, match.group(0)), re.M):
        errors.append(f"CHANGELOG.md: the {version} section has no entries")
    if not re.search(rf"^\[{re.escape(version)}\]: ", changelog, re.M):
        errors.append(f"CHANGELOG.md: add the [{version}] compare link")
    return errors


def prepare(root: Path, version: str, date: str) -> None:
    new = parse(version)
    dt.date.fromisoformat(date)

    changelog_path = root / "CHANGELOG.md"
    changelog = changelog_path.read_text()
    released = released_versions(changelog)
    if not released:
        raise ReleaseError("CHANGELOG.md: found no earlier release to compare with")
    previous = released[0]
    if new <= parse(previous):
        raise ReleaseError(f"{version} is not newer than the last release, {previous}")
    if "## [Unreleased]\n" not in changelog:
        raise ReleaseError("CHANGELOG.md: found no ## [Unreleased] section")
    if not re.search(r"^- ", section(changelog, "## [Unreleased]\n"), re.M):
        raise ReleaseError("CHANGELOG.md: the Unreleased section has no entries to release")

    old_link = f"[unreleased]: {REPO}/compare/{previous}...HEAD\n"
    if old_link not in changelog:
        raise ReleaseError(f"CHANGELOG.md: expected the link {old_link.strip()}")
    changelog = changelog.replace("## [Unreleased]\n", f"## [Unreleased]\n\n## [{version}] - {date}\n", 1)
    changelog = changelog.replace(
        old_link,
        f"[unreleased]: {REPO}/compare/{version}...HEAD\n[{version}]: {REPO}/compare/{previous}...{version}\n",
        1,
    )

    gradle_path = root / "build.gradle"
    gradle = gradle_path.read_text()
    if len(GRADLE_VERSION.findall(gradle)) != 1:
        raise ReleaseError("build.gradle: expected exactly one version = '...' line")

    gradle_path.write_text(GRADLE_VERSION.sub(f"version = '{version}'", gradle))
    for path in pin_files(root):
        path.write_text(PIN.sub(f"nf-core-utils@{version}", path.read_text()))
    changelog_path.write_text(changelog)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=["prepare", "check"])
    parser.add_argument("version", help="stable version without a v prefix, such as 0.8.0")
    parser.add_argument("--date", default=dt.date.today().isoformat(), help="release date for prepare (default: today)")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2], help=argparse.SUPPRESS)
    args = parser.parse_args(argv)

    prefix = "::error::" if os.environ.get("GITHUB_ACTIONS") == "true" else "error: "
    try:
        if args.command == "prepare":
            prepare(args.root, args.version, args.date)
        errors = check(args.root, args.version)
    except ReleaseError as error:
        print(f"{prefix}{error}", file=sys.stderr)
        return 1
    for error in errors:
        print(f"{prefix}{error}", file=sys.stderr)
    if errors:
        return 1
    if args.command == "prepare":
        print(f"Prepared {args.version}. Review the changelog section, then open the release-prep pull request.")
    else:
        print(f"build.gradle, validation pins and CHANGELOG.md agree on {args.version}.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
