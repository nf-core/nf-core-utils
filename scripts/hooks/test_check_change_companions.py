import subprocess
import tempfile
import unittest
from pathlib import Path

from check_change_companions import changed_files, missing_companions


class MissingCompanionsTest(unittest.TestCase):
    def test_docs_only_change_needs_nothing(self):
        self.assertEqual(missing_companions(["docs/NfCoreUtilities.md", "README.md"]), [])

    def test_code_with_spec_and_changelog_passes(self):
        changed = ["src/main/groovy/A.groovy", "src/test/groovy/ATest.groovy", "CHANGELOG.md"]
        self.assertEqual(missing_companions(changed), [])

    def test_validation_workflow_counts_as_a_test(self):
        changed = ["src/main/groovy/A.groovy", "validation/references/main.nf.test", "CHANGELOG.md"]
        self.assertEqual(missing_companions(changed), [])

    def test_code_alone_misses_both(self):
        self.assertEqual(len(missing_companions(["src/main/groovy/A.groovy"])), 2)

    def test_label_waives_the_changelog_but_not_the_test(self):
        missing = missing_companions(["src/main/groovy/A.groovy"], skip_changelog=True)
        self.assertEqual(len(missing), 1)
        self.assertIn("spec", missing[0])


class ChangedFilesTest(unittest.TestCase):
    def test_includes_committed_staged_unstaged_and_untracked_files(self):
        with tempfile.TemporaryDirectory() as repo:
            def git(*args):
                subprocess.run(["git", "-c", "user.name=t", "-c", "user.email=t@t", *args], cwd=repo, check=True, capture_output=True)

            def write(path):
                (Path(repo) / path).parent.mkdir(parents=True, exist_ok=True)
                (Path(repo) / path).write_text(path)

            git("init", "-q", "-b", "main")
            write("README.md")
            git("add", ".")
            git("commit", "-qm", "base")
            git("switch", "-qc", "topic")
            write("src/main/Committed.groovy")
            git("add", ".")
            git("commit", "-qm", "work")
            write("src/main/Staged.groovy")
            git("add", "src/main/Staged.groovy")
            write("README.md.new")
            (Path(repo) / "README.md").write_text("edited")
            write("src/test/Untracked.groovy")

            self.assertEqual(
                changed_files("main", cwd=repo),
                ["README.md", "README.md.new", "src/main/Committed.groovy", "src/main/Staged.groovy", "src/test/Untracked.groovy"],
            )


if __name__ == "__main__":
    unittest.main()
