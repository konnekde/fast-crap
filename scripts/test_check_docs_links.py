#!/usr/bin/env python3
"""Tests for check-docs-links.py: each case builds a throwaway repo with README.md and docs/*.md and expects the verdict."""

import os
import shutil
import subprocess
import sys
import tempfile
import unittest

SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "check-docs-links.py")


class CheckDocsLinksTest(unittest.TestCase):

    def setUp(self):
        self.root = tempfile.mkdtemp()
        os.makedirs(os.path.join(self.root, "scripts"))
        shutil.copy(SCRIPT, os.path.join(self.root, "scripts", "check-docs-links.py"))

    def tearDown(self):
        shutil.rmtree(self.root)

    def write(self, relative, text):
        path = os.path.join(self.root, relative)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(text)

    def run_check(self):
        done = subprocess.run([sys.executable, os.path.join(self.root, "scripts", "check-docs-links.py")],
                              capture_output=True, text=True)
        return done.returncode, done.stdout

    def test_a_clean_tree_passes(self):
        self.write("README.md", "# fast-crap\n\nNo links.\n")
        code, out = self.run_check()
        self.assertEqual(0, code, out)
        self.assertIn("PASS", out)

    def test_a_link_to_an_existing_file_passes(self):
        self.write("README.md", "# fast-crap\n\nSee [CI](ci.md).\n")
        self.write("ci.md", "# CI\n")
        self.assertEqual(0, self.run_check()[0])

    def test_a_link_to_a_missing_file_fails_with_its_line(self):
        self.write("README.md", "# fast-crap\n\nSee [CI](ci.md).\n")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn("README.md:3 ci.md", out)

    def test_an_anchor_with_its_heading_passes(self):
        self.write("README.md", "# fast-crap\n\n## Why fast-crap\n\nSee [why](#why-fast-crap).\n")
        self.assertEqual(0, self.run_check()[0])

    def test_an_anchor_without_a_heading_fails_with_file_line_and_anchor(self):
        self.write("README.md", "# fast-crap\n\n## Why fast-crap\n\nSee [why](#nope).\n")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn("README.md:5 #nope", out)

    def test_the_anchor_follows_githubs_rule(self):
        self.write("README.md", "# fast-crap\n\n"
                   "## What is the CRAP metric?\n\n"
                   "### PHP, JavaScript and TypeScript in a Maven build\n\n"
                   "### The `--sources` flag\n\n"
                   "## Snake_case stays\n\n"
                   "## Same\n\n## Same\n\n"
                   "[a](#what-is-the-crap-metric) [b](#php-javascript-and-typescript-in-a-maven-build) "
                   "[c](#the---sources-flag) [d](#snake_case-stays) [e](#same) [f](#same-1)\n")
        code, out = self.run_check()
        self.assertEqual(0, code, out)

    def test_the_second_duplicate_heading_is_not_the_first(self):
        self.write("README.md", "# fast-crap\n\n## Same\n\n## Same\n\n[g](#same-2)\n")
        self.assertIn("README.md:7 #same-2", self.run_check()[1])

    def test_a_hash_line_in_a_fence_is_no_heading(self):
        self.write("README.md", "# fast-crap\n\n```text\n# Linux\n```\n\nSee [linux](#linux).\n")
        self.assertIn("README.md:7 #linux", self.run_check()[1])

    def test_a_hash_line_in_an_indented_fence_is_no_heading(self):
        self.write("README.md", "# fast-crap\n\n- the JSON:\n\n  ```json\n  # Linux\n  ```\n\n[linux](#linux)\n")
        self.assertIn("README.md:9 #linux", self.run_check()[1])

    def test_a_link_in_a_fence_is_not_checked(self):
        self.write("README.md", "# fast-crap\n\n```text\n[a](missing.md)\n```\n\n- x\n\n  ```text\n  [b](gone.md)\n  ```\n")
        self.assertEqual(0, self.run_check()[0])

    def test_a_link_whose_text_wraps_is_reported_at_the_line_holding_its_target(self):
        self.write("README.md", "# fast-crap\n\nSee [the text\nthat wraps](missing.md).\n")
        self.assertIn("README.md:4 missing.md", self.run_check()[1])

    def test_links_resolve_from_the_folder_of_the_linking_page(self):
        self.write("README.md", "# fast-crap\n")
        self.write("agents/M.md", "# M\n")
        self.write("docs/images/a.svg", "<svg/>\n")
        self.write("docs/x.md", "# X\n\n[a](../agents/M.md) ![b](images/a.svg)\n")
        self.assertEqual(0, self.run_check()[0])
        self.write("docs/x.md", "# X\n\n[a](agents/M.md)\n\n![b](docs/images/a.svg)\n")
        out = self.run_check()[1]
        self.assertIn("docs/x.md:3 agents/M.md", out)
        self.assertIn("docs/x.md:5 docs/images/a.svg", out)

    def test_an_anchor_into_another_page_is_looked_up_on_that_page(self):
        self.write("README.md", "# fast-crap\n")
        self.write("docs/javascript.md", "# JavaScript\n\n## Path globs\n")
        self.write("docs/php.md", "# PHP\n\n## Other\n\n[a](javascript.md#path-globs) [b](javascript.md#other)\n")
        out = self.run_check()[1]
        self.assertNotIn("javascript.md#path-globs", out)
        self.assertIn("docs/php.md:5 javascript.md#other", out)

    def test_a_link_to_a_directory_passes_and_mailto_is_skipped(self):
        self.write("README.md", "# fast-crap\n\n[agents](agents/) [mail](mailto:info@konnek.de)\n")
        self.write("agents/M.md", "# M\n")
        self.assertEqual(0, self.run_check()[0])

    def test_the_releases_link_passes_in_the_readme_only(self):
        self.write("README.md", "# fast-crap\n\n[latest](../../releases/latest)\n")
        self.assertEqual(0, self.run_check()[0])
        self.write("docs/x.md", "# X\n\n[latest](../../releases/latest)\n")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertIn("docs/x.md:3 ../../releases/latest", out)

    def test_any_other_link_leaving_the_repo_fails(self):
        self.write("README.md", "# fast-crap\n\n[up](../) [issues](../../issues)\n")
        self.write("docs/x.md", "# X\n\n[up](../../)\n")
        out = self.run_check()[1]
        self.assertIn("README.md:3 ../ (leaves the repo)", out)
        self.assertIn("README.md:3 ../../issues (leaves the repo)", out)
        self.assertIn("docs/x.md:3 ../../ (leaves the repo)", out)

    def test_two_broken_links_give_two_lines(self):
        self.write("README.md", "# fast-crap\n\n[a](one.md)\n")
        self.write("docs/x.md", "# X\n\n[b](two.md)\n")
        code, out = self.run_check()
        self.assertEqual(1, code)
        self.assertEqual(["README.md:3 one.md (no such file)", "docs/x.md:3 two.md (no such file)"],
                         [l.strip(" -") for l in out.splitlines() if ".md:" in l])

    def test_an_anchor_on_a_directory_fails(self):
        self.write("README.md", "# fast-crap\n\n[a](agents/#m)\n")
        self.write("agents/M.md", "# M\n")
        self.assertIn("README.md:3 agents/#m (no such anchor)", self.run_check()[1])

    def test_an_https_link_is_not_checked(self):
        self.write("README.md", "# fast-crap\n\nSee [Central](https://central.sonatype.com/x#y).\n")
        self.assertEqual(0, self.run_check()[0])


if __name__ == "__main__":
    unittest.main()
