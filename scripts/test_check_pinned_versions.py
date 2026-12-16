#!/usr/bin/env python3
"""Tests for check-pinned-versions.py: each case builds a throwaway repo with one workflow and expects PASS or its FC-PIN id."""

import os
import shutil
import subprocess
import sys
import tempfile
import unittest

SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "check-pinned-versions.py")

WORKFLOW = """name: CI
jobs:
  check:
    steps:
      - uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6.3.0
        with:
          java-version: %s
"""


class CheckPinnedVersionsTest(unittest.TestCase):

    def setUp(self):
        self.root = tempfile.mkdtemp()
        os.makedirs(os.path.join(self.root, "scripts"))
        shutil.copy(SCRIPT, os.path.join(self.root, "scripts", "check-pinned-versions.py"))

    def tearDown(self):
        shutil.rmtree(self.root)

    def write(self, relative, text):
        path = os.path.join(self.root, relative)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(text)

    def run_check(self):
        done = subprocess.run([sys.executable, os.path.join(self.root, "scripts", "check-pinned-versions.py")],
                              capture_output=True, text=True)
        return done.returncode, done.stdout

    def test_passes_without_workflows(self):
        code, out = self.run_check()
        self.assertEqual(0, code)
        self.assertIn("PASS", out)

    def test_exact_versions_pass(self):
        for value in ("'21.0.13+2'", "21.0.13", '"21.0.13+2"', "'21.0.13+2' # Temurin", "3.12.4", "22.11.0"):
            self.write(".github/workflows/ci.yml", WORKFLOW % value)
            code, out = self.run_check()
            self.assertEqual(0, code, f"{value}: {out}")

    def test_floating_versions_fail(self):
        for value in ("21", "'21'", "21.x", "'21.0'", "lts/*", ">=21", "latest", "${{ matrix.java }}"):
            self.write(".github/workflows/ci.yml", WORKFLOW % value)
            code, out = self.run_check()
            self.assertEqual(1, code, value)
            self.assertIn("FC-PIN-TOOL-VERSION", out)
            self.assertIn(".github/workflows/ci.yml:7", out)

    def test_node_and_python_versions_are_checked_too(self):
        self.write(".github/workflows/ci.yml", WORKFLOW % "21.0.13" + "          node-version: 22\n          python-version: '3.x'\n")
        out = self.run_check()[1]
        self.assertIn("node-version", out)
        self.assertIn("python-version", out)

    def test_yaml_extension_is_checked(self):
        self.write(".github/workflows/release.yaml", WORKFLOW % "21")
        self.assertEqual(1, self.run_check()[0])


if __name__ == "__main__":
    unittest.main()
