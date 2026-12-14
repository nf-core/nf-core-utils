import tempfile
import unittest
from pathlib import Path

import prepare_release as release

REPO = "https://github.com/nf-core/nf-core-utils"
CHANGELOG = f"""# Changelog

## [Unreleased]

### Added

- A new function.

## [0.7.0] - 2026-10-30

### Fixed

- An old fix.

[unreleased]: {REPO}/compare/0.7.0...HEAD
[0.7.0]: {REPO}/compare/0.6.0...0.7.0
"""


class PrepareReleaseTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.root = Path(self.tmp.name)
        self.write("build.gradle", "plugins {}\n\nversion = '0.7.0'\n")
        self.write("CHANGELOG.md", CHANGELOG)
        self.write("validation/nextflow.config", "plugins {\n    id 'nf-core-utils@0.7.0'\n}\n")
        self.write("validation/nf-test.config", 'options "-plugins nf-core-utils@0.7.0 --x"\n')
        self.write("validation/remote/nextflow.config", "plugins { id 'nf-core-utils@0.7.0-dev' }\n")
        self.write("validation/README.md", "nextflow run . -plugins nf-core-utils@0.4.0\n")
        self.write("validation/.nf-test/tests/x/nextflow.config", "id 'nf-core-utils@0.1.0'\n")

    def tearDown(self):
        self.tmp.cleanup()

    def write(self, name, text):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text)

    def read(self, name):
        return (self.root / name).read_text()

    def test_prepare_moves_every_pin_and_dates_the_changelog(self):
        release.prepare(self.root, "0.8.0", "2026-12-08")

        self.assertEqual(release.check(self.root, "0.8.0"), [])
        self.assertIn("version = '0.8.0'", self.read("build.gradle"))
        self.assertIn("nf-core-utils@0.8.0'", self.read("validation/remote/nextflow.config"))
        self.assertIn("nf-core-utils@0.8.0 --x", self.read("validation/nf-test.config"))
        changelog = self.read("CHANGELOG.md")
        self.assertIn("## [Unreleased]\n\n## [0.8.0] - 2026-12-08\n\n### Added\n\n- A new function.", changelog)
        self.assertIn(f"[unreleased]: {REPO}/compare/0.8.0...HEAD\n[0.8.0]: {REPO}/compare/0.7.0...0.8.0\n", changelog)

    def test_prepare_leaves_docs_and_nf_test_work_alone(self):
        release.prepare(self.root, "0.8.0", "2026-12-08")

        self.assertIn("nf-core-utils@0.4.0", self.read("validation/README.md"))
        self.assertIn("nf-core-utils@0.1.0", self.read("validation/.nf-test/tests/x/nextflow.config"))

    def test_prepare_refuses_versions_that_are_not_newer(self):
        for version in ["0.7.0", "0.6.9", "v0.8.0", "0.7.0-rc.1"]:
            with self.subTest(version=version), self.assertRaises(release.ReleaseError):
                release.prepare(self.root, version, "2026-12-08")
        self.assertIn("version = '0.7.0'", self.read("build.gradle"))

    def test_prepare_refuses_an_empty_unreleased_section(self):
        self.write("CHANGELOG.md", CHANGELOG.replace("### Added\n\n- A new function.\n\n", ""))

        with self.assertRaisesRegex(release.ReleaseError, "no entries"):
            release.prepare(self.root, "0.8.0", "2026-12-08")
        self.assertIn("version = '0.7.0'", self.read("build.gradle"))

    def test_check_names_each_file_that_disagrees(self):
        errors = release.check(self.root, "0.7.0")

        self.assertEqual(
            errors,
            ["validation/remote/nextflow.config: pins nf-core-utils@0.7.0-dev, expected 0.7.0"],
        )

    def test_check_needs_the_gradle_version_and_a_changelog_section(self):
        errors = "\n".join(release.check(self.root, "0.8.0"))

        self.assertIn("build.gradle", errors)
        self.assertIn("## [0.8.0] - YYYY-MM-DD", errors)

    def test_check_defaults_to_the_gradle_version(self):
        self.write("validation/remote/nextflow.config", "plugins { id 'nf-core-utils@0.7.0' }\n")

        self.assertEqual(release.check(self.root), [])

    def test_dev_version_moves_pins_and_leaves_the_changelog(self):
        release.prepare(self.root, "0.8.0-dev", "2026-12-08")

        self.assertEqual(release.check(self.root), [])
        self.assertIn("version = '0.8.0-dev'", self.read("build.gradle"))
        self.assertIn("nf-core-utils@0.8.0-dev --x", self.read("validation/nf-test.config"))
        self.assertEqual(self.read("CHANGELOG.md"), CHANGELOG)

    def test_dev_version_must_follow_the_last_release(self):
        with self.assertRaisesRegex(release.ReleaseError, "not newer"):
            release.prepare(self.root, "0.7.0-dev", "2026-12-08")

    def test_prepare_refuses_a_date_that_is_not_iso(self):
        with self.assertRaisesRegex(release.ReleaseError, "date"):
            release.prepare(self.root, "0.8.0", "08/12/2026")

    def test_prepare_refuses_a_changelog_without_unreleased(self):
        self.write("CHANGELOG.md", CHANGELOG.replace("## [Unreleased]\n", ""))

        with self.assertRaisesRegex(release.ReleaseError, "Unreleased"):
            release.prepare(self.root, "0.8.0", "2026-12-08")
        self.assertIn("version = '0.7.0'", self.read("build.gradle"))

    def test_prepare_writes_nothing_without_pins(self):
        for name in ["validation/nextflow.config", "validation/nf-test.config", "validation/remote/nextflow.config"]:
            (self.root / name).unlink()

        with self.assertRaisesRegex(release.ReleaseError, "no nf-core-utils"):
            release.prepare(self.root, "0.8.0", "2026-12-08")
        self.assertIn("version = '0.7.0'", self.read("build.gradle"))
        self.assertEqual(self.read("CHANGELOG.md"), CHANGELOG)

    def test_prepare_finds_an_unreleased_heading_with_trailing_text(self):
        self.write("CHANGELOG.md", CHANGELOG.replace("## [Unreleased]\n", "## [Unreleased] \n"))

        release.prepare(self.root, "0.8.0", "2026-12-08")

        self.assertEqual(release.check(self.root), [])
        self.assertIn("## [Unreleased] \n\n## [0.8.0] - 2026-12-08\n\n### Added", self.read("CHANGELOG.md"))

    def test_notes_prints_the_release_section(self):
        release.prepare(self.root, "0.8.0", "2026-12-08")

        self.assertEqual(release.notes(self.root, "0.8.0"), "### Added\n\n- A new function.\n")
        self.assertEqual(release.notes(self.root, "0.7.0"), "### Fixed\n\n- An old fix.\n")
        with self.assertRaises(release.ReleaseError):
            release.notes(self.root, "0.9.0")

    def test_check_rejects_a_section_without_entries(self):
        self.write("CHANGELOG.md", CHANGELOG.replace("## [Unreleased]\n", "## [Unreleased]\n\n## [0.8.0] - 2026-12-08\n\n### Added\n\n## [0.7.1] - 2026-11-01\n"))

        self.assertIn("CHANGELOG.md: the 0.8.0 section has no entries", release.check(self.root, "0.8.0"))


if __name__ == "__main__":
    unittest.main()
