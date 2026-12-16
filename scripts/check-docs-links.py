#!/usr/bin/env python3
"""Checks every relative link and #anchor in README.md and docs/*.md.

A failure line is `<page>:<line> <target>` with the reason. Exit code is non-zero if any link fails.
"""

import glob
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
README = os.path.join(ROOT, "README.md")
RELEASES = "../../releases/"

LINK_RE = re.compile(r"!?\[[^\]]*\]\(([^)\s]+)\)")
HEADING_RE = re.compile(r"^#{1,6}\s+(.+?)\s*$", re.M)
FENCE_RE = re.compile(r"^\s*(`{3,}|~{3,})(.*)$")
EXTERNAL = ("http://", "https://", "mailto:")


def read(path):
    with open(path, encoding="utf-8") as fh:
        return fh.read()


def rel(path):
    return os.path.relpath(path, ROOT)


def prose(path):
    """The page with every fenced line emptied, so line numbers stay."""
    kept, fence_len, fence_char = [], 0, ""
    for line in read(path).splitlines():
        fence = FENCE_RE.match(line)
        if fence:
            marker, rest = fence.groups()
            if not fence_len:
                fence_len, fence_char = len(marker), marker[0]
                line = ""
            elif marker[0] == fence_char and len(marker) >= fence_len and not rest.strip():
                fence_len, fence_char = 0, ""
                line = ""
        if fence_len:
            line = ""
        kept.append(line)
    return "\n".join(kept)


def pages():
    return [README] + sorted(glob.glob(os.path.join(ROOT, "docs", "*.md")))


def links(text):
    """Each link target with the line holding its `](`; the link text may wrap."""
    for found in LINK_RE.finditer(text):
        yield text.count("\n", 0, found.start(1)) + 1, found.group(1)


def anchors(path):
    seen, found = {}, set()
    if not os.path.isfile(path):
        return found
    for title in HEADING_RE.findall(prose(path)):
        base = slug(title)
        found.add(base if base not in seen else f"{base}-{seen[base]}")
        seen[base] = seen.get(base, 0) + 1
    return found


def slug(title):
    return re.sub(r"[^\w\- ]", "", title.lower()).replace(" ", "-")


def problem(page, target):
    if target.startswith(EXTERNAL):
        return None
    path, _, anchor = target.partition("#")
    if page == README and path.startswith(RELEASES):
        return None
    resolved = os.path.normpath(os.path.join(os.path.dirname(page), path)) if path else page
    if os.path.commonpath([ROOT, resolved]) != ROOT:
        return "leaves the repo"
    if not os.path.exists(resolved):
        return "no such file"
    if anchor and anchor not in anchors(resolved):
        return "no such anchor"
    return None


def check_links():
    fails = []
    for page in pages():
        for line, target in links(prose(page)):
            reason = problem(page, target)
            if reason:
                fails.append(f"{rel(page)}:{line} {target} ({reason})")
    return fails


def main():
    fails = check_links()
    print(f"[links] {'OK' if not fails else f'FAIL ({len(fails)})'}")
    for f in fails:
        print(f"    - {f}")
    print(f"\n{'PASS' if not fails else 'FAIL'}: {len(fails)} problem(s)")
    return 0 if not fails else 1


if __name__ == "__main__":
    sys.exit(main())
