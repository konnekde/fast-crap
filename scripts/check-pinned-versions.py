#!/usr/bin/env python3
"""Checks that every java-version, node-version and python-version in .github/workflows/ is one exact version.

Fails on 21, 21.x, lts/*, >=21 and the like; passes on 21.0.13+2 (CLAUDE.md: Pin every dependency to one exact version).
Exit code is non-zero if any workflow fails. A repo with no workflows prints PASS.
"""

import glob
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WORKFLOWS = os.path.join(ROOT, ".github", "workflows")

TOOL_VERSION_RE = re.compile(r"^\s*(?:-\s+)?((?:java|node|python)-version)\s*:\s*(.*?)\s*$")
EXACT_VERSION_RE = re.compile(r"^\d+\.\d+\.\d+(?:[+-][0-9A-Za-z.+-]+)?$")


def version_value(raw):
    """The value without its quotes and trailing comment."""
    quoted = re.match(r"""^(["'])(.*?)\1""", raw)
    return quoted.group(2) if quoted else raw.split(" #", 1)[0].strip()


def check_workflow(path):
    fails = []
    with open(path, encoding="utf-8") as fh:
        for number, line in enumerate(fh, 1):
            found = TOOL_VERSION_RE.match(line)
            if found and not EXACT_VERSION_RE.match(version_value(found.group(2))):
                fails.append(f"FC-PIN-TOOL-VERSION: Found {found.group(1)}: {found.group(2)} at {os.path.relpath(path, ROOT)}:{number}. "
                             f"Write one exact version, e.g. '21.0.13+2'. Why: a floating version changes the build without a commit.")
    return fails


def main():
    paths = sorted(glob.glob(os.path.join(WORKFLOWS, "*.yml")) + glob.glob(os.path.join(WORKFLOWS, "*.yaml")))
    fails = [fail for path in paths for fail in check_workflow(path)]
    print(f"[tool versions] {'OK' if not fails else f'FAIL ({len(fails)})'}")
    for fail in fails:
        print(f"    - {fail}")
    print(f"\n{'PASS' if not fails else 'FAIL'}: {len(fails)} problem(s)")
    return 0 if not fails else 1


if __name__ == "__main__":
    sys.exit(main())
