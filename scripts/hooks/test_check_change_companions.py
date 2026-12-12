import unittest

from check_change_companions import missing_companions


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


if __name__ == "__main__":
    unittest.main()
