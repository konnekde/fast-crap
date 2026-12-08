#!/usr/bin/env python3
"""Tests for check-wiki-docs.py: each case builds a throwaway repo with one plan problem and expects its FC-PR id."""

import os
import shutil
import subprocess
import sys
import tempfile
import unittest

SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "check-wiki-docs.py")

MAIN_PLAN = """# Feature

## 1. Product requirements
A developer sees which methods exceed the threshold.
## 2. System architecture
Not requested.
## 3. Program design
Not requested.
## 4. Vertical slices
Not requested.
"""

SUB_PLAN = """# Slice 1 -- See the worst methods

## The change
x
## The tests that prove it
x
## How a human sees it working
x
## Depends on
Nothing.
"""


class CheckWikiDocsTest(unittest.TestCase):

    def setUp(self):
        self.root = tempfile.mkdtemp()
        os.makedirs(os.path.join(self.root, "scripts"))
        shutil.copy(SCRIPT, os.path.join(self.root, "scripts", "check-wiki-docs.py"))

    def tearDown(self):
        shutil.rmtree(self.root)

    def write(self, relative, text):
        path = os.path.join(self.root, relative)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(text)

    def run_check(self):
        done = subprocess.run([sys.executable, os.path.join(self.root, "scripts", "check-wiki-docs.py")],
                              capture_output=True, text=True)
        return done.returncode, done.stdout

    def test_passes_without_plans(self):
        code, out = self.run_check()
        self.assertEqual(0, code)
        self.assertIn("PASS", out)

    def test_passes_on_a_well_formed_single_plan(self):
        self.write("wiki/plans/feature.md", MAIN_PLAN)
        code, out = self.run_check()
        self.assertEqual(0, code, out)

    def test_placeholder_fails(self):
        self.write("wiki/plans/feature.md", MAIN_PLAN + "The flag is TBD.\n")
        self.assertIn("FC-PR-NEVER-TBD", self.run_check()[1])

    def test_non_ascii_fails(self):
        self.write("wiki/plans/feature.md", MAIN_PLAN + "café\n")
        self.assertIn("FC-PR-PLAN-ASCII", self.run_check()[1])

    def test_too_long_fails(self):
        self.write("wiki/plans/feature.md", MAIN_PLAN + "x" * 20001 + "\n")
        self.assertIn("FC-PR-PLAN-SIZE", self.run_check()[1])

    def test_missing_phase_fails(self):
        self.write("wiki/plans/feature.md", "# Feature\n\n## 1. Product requirements\ntext\n")
        self.assertIn("FC-PR-DROPPED-PHASE-HEADING", self.run_check()[1])

    def test_sub_plan_naming_and_linking(self):
        self.write("wiki/plans/feature.md", MAIN_PLAN)
        self.write("wiki/plans/feature/first.md", SUB_PLAN)
        out = self.run_check()[1]
        self.assertIn("FC-PR-SUBPLAN-NAME", out)
        self.assertIn("FC-PR-MAIN-LINKS-SUBPLANS", out)
        self.assertIn("FC-PR-USECASE-COUNT-MATCHES", out)

    def test_nested_folder_fails(self):
        self.write("wiki/plans/feature.md", MAIN_PLAN)
        self.write("wiki/plans/feature/deeper/1-a.md", SUB_PLAN)
        self.assertIn("FC-PR-ONE-NESTING-LEVEL", self.run_check()[1])

    def test_two_slice_headings_fail(self):
        self.write("wiki/plans/feature.md", MAIN_PLAN + "# Slice 1 -- a\n# Slice 2 -- b\n")
        self.assertIn("FC-PR-ONE-SLICE-PER-FILE", self.run_check()[1])

    def test_sub_plan_without_four_sections_fails(self):
        plan = MAIN_PLAN.replace("Not requested.\n", "1. [A](feature/1-a.md)\n", 3)
        self.write("wiki/plans/feature.md", plan.replace("1. [A](feature/1-a.md)\n", "Not requested.\n", 2))
        self.write("wiki/plans/feature/1-a.md", "# Slice 1 -- a\n## The change\n")
        self.assertIn("FC-PR-SUBPLAN-FOUR-SECTIONS", self.run_check()[1])

    def test_shipped_plans_are_left_alone(self):
        self.write("wiki/plans/done/old.md", "TBD é\n")
        self.assertEqual(0, self.run_check()[0])

    def test_conversation_reference_and_bad_open_question_fail(self):
        self.write("wiki/plans/feature.md", MAIN_PLAN + "As discussed, go.\nOpen question: what.\n")
        out = self.run_check()[1]
        self.assertIn("FC-PR-NEVER-AS-DISCUSSED", out)
        self.assertIn("FC-PR-OPEN-QUESTION-FORM", out)

    def test_branch_coverage_is_not_an_invented_branch(self):
        self.write("wiki/plans/feature.md", MAIN_PLAN + "Branch coverage is reported.\n")
        self.assertEqual(0, self.run_check()[0])
        self.write("wiki/plans/feature.md", MAIN_PLAN + "Use a new branch named x.\n")
        self.assertIn("FC-PR-NEVER-INVENT-BRANCH", self.run_check()[1])


if __name__ == "__main__":
    unittest.main()
