#!/usr/bin/env python3
"""Prepare or check the files that name the plugin version.

    prepare_release.py prepare 0.8.0 [--date YYYY-MM-DD]
    prepare_release.py prepare 0.9.0-dev
    prepare_release.py check [VERSION]
    prepare_release.py notes 0.8.0

`prepare` sets `version` in build.gradle and moves every `nf-core-utils@<version>`
plugin pin under validation/ to the new version. For a stable version it also
turns the changelog's Unreleased section into a dated release section and
rebuilds the compare links. A `-dev` version leaves the changelog alone: it is
what `main` carries between releases. Nothing is written unless every file can
be updated.

`check` runs on every pull request and in release.yml before publishing. The
version defaults to the one in build.gradle. build.gradle and every validation
pin must agree on it, and a stable version needs a dated changelog section with
entries.

`notes` prints a release's changelog section, which release.yml uses as the
GitHub release notes. None of these commands tags or publishes anything.
"""

from __future__ import annotations

import argparse
import datetime as dt
import os
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "hooks"))
from check_changelog_links import DEFINITION, HEADING, VERSION, expected_links  # noqa: E402

SEMVER = re.compile(r"^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)(-[0-9A-Za-z.-]+)?$")
GRADLE_VERSION = re.compile(r"^version = '([^']*)'$", re.M)
PIN = re.compile(r"nf-core-utils@([0-9][0-9A-Za-z.+-]*)")
PIN_SUFFIXES = {".config", ".sh", ".nf"}
SKIP_DIRS = {".nf-test", ".nextflow", "work", "results"}
RELEASE_HEADING = re.compile(r"^## \[(\d+\.\d+\.\d+)\] - \d{4}-\d{2}-\d{2}$", re.M)
UNRELEASED = "## [Unreleased]"


class ReleaseError(Exception):
    pass


def parse(version: str) -> tuple[tuple[int, int, int], bool]:
    """Return the X.Y.Z core and whether the version is stable."""
    match = SEMVER.match(version)
    if not match:
        raise ReleaseError(f"expected a version such as 0.8.0 or 0.9.0-dev, got {version!r}")
    return tuple(int(part) for part in match.groups()[:3]), match.group(4) is None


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


def heading_end(changelog: str, heading: str) -> int:
    """Where the line of the first `## ` heading starting with `heading` ends."""
    match = re.search(rf"^{re.escape(heading)}.*\n", changelog, re.M)
    if not match:
        raise ReleaseError(f"CHANGELOG.md: found no {heading} section")
    return match.end()


def section(changelog: str, heading: str) -> str:
    """The text under a `## ` heading line, up to the next heading or the link definitions."""
    rest = changelog[heading_end(changelog, heading) :]
    end = re.search(r"^(## |\[[^\]]+\]: )", rest, re.M)
    return rest if end is None else rest[: end.start()]


def has_entries(text: str) -> bool:
    return re.search(r"^- ", text, re.M) is not None


def gradle_version(root: Path) -> str:
    versions = GRADLE_VERSION.findall((root / "build.gradle").read_text())
    if len(versions) != 1:
        raise ReleaseError(f"build.gradle: expected exactly one version = '...' line, found {versions}")
    return versions[0]


def relink(changelog: str) -> str:
    """Replace the release link definitions with the ones the headings call for."""
    lines = changelog.splitlines(keepends=True)
    links = [i for i, line in enumerate(lines) if (m := DEFINITION.match(line)) and VERSION.match(m.group(1))]
    if not links:
        raise ReleaseError("CHANGELOG.md: found no release links to update")
    block = "".join(f"[{label}]: {url}\n" for label, url in expected_links(HEADING.findall(changelog)))
    kept = [line for i, line in enumerate(lines) if i not in links]
    kept.insert(links[0], block)
    return "".join(kept)


def check(root: Path, version: str | None = None) -> list[str]:
    errors = []
    try:
        gradle = gradle_version(root)
    except ReleaseError as error:
        return [str(error)]
    version = version or gradle
    _, stable = parse(version)

    if gradle != version:
        errors.append(f"build.gradle: expected version = '{version}', found '{gradle}'")

    files = pin_files(root)
    if not files:
        errors.append("validation/: found no nf-core-utils@<version> plugin pins")
    for path in files:
        for pinned in sorted(set(PIN.findall(path.read_text())) - {version}):
            errors.append(f"{path.relative_to(root)}: pins nf-core-utils@{pinned}, expected {version}")

    if stable:
        changelog = (root / "CHANGELOG.md").read_text()
        if version not in released_versions(changelog):
            errors.append(f"CHANGELOG.md: add a dated section, ## [{version}] - YYYY-MM-DD")
        elif not has_entries(section(changelog, f"## [{version}] - ")):
            errors.append(f"CHANGELOG.md: the {version} section has no entries")
    return errors


def prepare(root: Path, version: str, date: str) -> None:
    new, stable = parse(version)
    try:
        dt.date.fromisoformat(date)
    except ValueError:
        raise ReleaseError(f"expected a date such as 2026-12-08, got {date!r}") from None

    changelog_path = root / "CHANGELOG.md"
    changelog = changelog_path.read_text()
    released = released_versions(changelog)
    if not released:
        raise ReleaseError("CHANGELOG.md: found no earlier release to compare with")
    if new <= parse(released[0])[0]:
        raise ReleaseError(f"{version} is not newer than the last release, {released[0]}")

    writes = {}
    if stable:
        if not has_entries(section(changelog, UNRELEASED)):
            raise ReleaseError("CHANGELOG.md: the Unreleased section has no entries to release")
        at = heading_end(changelog, UNRELEASED)
        changelog = f"{changelog[:at]}\n## [{version}] - {date}\n{changelog[at:]}"
        writes[changelog_path] = relink(changelog)

    gradle_path = root / "build.gradle"
    gradle_version(root)
    writes[gradle_path] = GRADLE_VERSION.sub(f"version = '{version}'", gradle_path.read_text())

    files = pin_files(root)
    if not files:
        raise ReleaseError("validation/: found no nf-core-utils@<version> plugin pins")
    for path in files:
        writes[path] = PIN.sub(f"nf-core-utils@{version}", path.read_text())

    for path, text in writes.items():
        path.write_text(text)


def notes(root: Path, version: str) -> str:
    if not parse(version)[1]:
        raise ReleaseError(f"only stable versions have release notes, got {version}")
    changelog = (root / "CHANGELOG.md").read_text()
    if version not in released_versions(changelog):
        raise ReleaseError(f"CHANGELOG.md: found no dated section for {version}")
    text = section(changelog, f"## [{version}] - ").strip("\n")
    if not has_entries(text):
        raise ReleaseError(f"CHANGELOG.md: the {version} section has no entries")
    return text + "\n"


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=["prepare", "check", "notes"])
    parser.add_argument("version", nargs="?", help="such as 0.8.0 or 0.9.0-dev; check defaults to build.gradle's")
    parser.add_argument("--date", default=dt.date.today().isoformat(), help="release date for prepare (default: today)")
    parser.add_argument("--root", type=Path, default=Path(__file__).resolve().parents[2], help=argparse.SUPPRESS)
    args = parser.parse_args(argv)
    if args.command != "check" and not args.version:
        parser.error(f"{args.command} needs a version")

    prefix = "::error::" if os.environ.get("GITHUB_ACTIONS") == "true" else "error: "
    try:
        if args.command == "notes":
            sys.stdout.write(notes(args.root, args.version))
            return 0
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
    version = args.version or gradle_version(args.root)
    if args.command == "prepare":
        print(f"Prepared {version}. Review the diff, then open a pull request.")
    else:
        print(f"build.gradle and the validation pins agree on {version}.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
