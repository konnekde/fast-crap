#!/usr/bin/env python3
"""Lint for the plan files in wiki/plans/ (rules: agents/PLANNING_RULES.md).

Every failure message starts with its FC-PR-* id. Exit code is non-zero if any check fails.
A repo with no wiki/plans prints PASS.
"""

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PLANS = os.path.join(ROOT, "wiki", "plans")
DONE = os.path.join(PLANS, "done")
TEST_LIST = "test-list.md"

MAX_PLAN_CHARS = 20000

MD_LINK_RE = re.compile(r"(?<!!)\[[^\]]*\]\(([^)]+)\)")
FENCE_RE = re.compile(r"^\s*(`{3,}|~{3,})(.*)$")
SLICE_HEADING_RE = re.compile(r"^#{1,6}\s+slice\b", re.IGNORECASE)
SUB_PLAN_NAME_RE = re.compile(r"^\d+-[a-z0-9]+(?:-[a-z0-9]+)*\.md$")
PHASE_RE = re.compile(r"^## (\d)\. ", re.M)
OPEN_QUESTION_RE = re.compile(r"Open question: .+?\. Options: .+? / .+?\. Decided by: .+?\.")
INTERNALS_RE = re.compile(
    r"\b[A-Z][a-z]+[A-Z]\w*(Visitor|Reader|Analyzer|Collector|Mojo|Service|Parser|Impl)\b"
    r"|\b(INVOKEVIRTUAL|MethodNode|ClassNode)\b|\{\s*\""
)
BODY_LINE_RE = re.compile(r"^\s+(return|if|for|while|final|var|throw|try)\b", re.M)
SUB_PLAN_SECTIONS = ("## The change", "## The tests that prove it", "## How a human sees it working", "## Depends on")
DOC = "agents/PLANNING_RULES.md"


def read(path):
    with open(path, encoding="utf-8") as fh:
        return fh.read()


def rel(path):
    return os.path.relpath(path, ROOT)


def message(rule_id, found, instead, why, anchor):
    return f"{rule_id}: {found}. {instead} Why: {why}. See {DOC}#{anchor}."


def lines_outside_fences(text):
    fence_len, fence_char = 0, ""
    for line in text.splitlines():
        fence = FENCE_RE.match(line)
        if fence:
            marker, rest = fence.groups()
            if not fence_len:
                fence_len, fence_char = len(marker), marker[0]
                continue
            if marker[0] == fence_char and len(marker) >= fence_len and not rest.strip():
                fence_len, fence_char = 0, ""
                continue
        if not fence_len:
            yield line


def slice_headings(text):
    return [l for l in lines_outside_fences(text) if SLICE_HEADING_RE.match(l)]


def linked_paths(text, base):
    for target in MD_LINK_RE.findall("\n".join(lines_outside_fences(text))):
        target = target.strip().split("#", 1)[0].split("?", 1)[0]
        if not target or target.startswith(("http://", "https://", "mailto:", "data:")):
            continue
        yield os.path.normpath(os.path.join(base, target))


def is_test_list(name):
    """A plan folder's test list: `test-list.md`, or one slice's `<n>-<slice-name>-test-list.md` beside it."""
    return name == TEST_LIST or name.endswith("-" + TEST_LIST)


def plan_files():
    """Plans still being built. Everything under wiki/plans/done/ is shipped and is left alone."""
    for dirpath, _, filenames in os.walk(PLANS):
        if dirpath == DONE or dirpath.startswith(DONE + os.sep):
            continue
        for name in sorted(filenames):
            if name.endswith(".md") and not is_test_list(name):
                yield os.path.join(dirpath, name)


def check_plan_size_and_slices():
    fails = []
    for path in plan_files():
        text = read(path)
        if len(text) > MAX_PLAN_CHARS:
            fails.append(message("FC-PR-PLAN-SIZE", f"Found {rel(path)} with {len(text)} characters, over the {MAX_PLAN_CHARS} limit",
                                 "Move the next use case into its own sub-plan and link it.",
                                 "a plan file the tooling cannot hold in one read gets built from a fragment", "step-4-obey-the-file-rules"))
        headings = slice_headings(text)
        if len(headings) > 1:
            fails.append(message("FC-PR-ONE-SLICE-PER-FILE", f"Found {len(headings)} slice sections in {rel(path)}",
                                 "Give each further slice its own sub-plan.",
                                 "one plan file holds at most one use case", "step-3-count-the-use-cases-then-pick-the-files"))
    return fails


def check_plan_layout():
    fails = []
    for entry in sorted(os.listdir(PLANS)):
        folder = os.path.join(PLANS, entry)
        if not os.path.isdir(folder) or folder == DONE:
            continue
        main = os.path.join(PLANS, f"{entry}.md")
        if not os.path.isfile(main):
            fails.append(message("FC-PR-MAIN-PLAN-EXISTS", f"Found the folder wiki/plans/{entry}/ without a main plan at {rel(main)}",
                                 "Write the main plan, or remove the folder.", "every sub-plan hangs off a main plan", "step-3-count-the-use-cases-then-pick-the-files"))
            continue
        linked = set(linked_paths(read(main), PLANS))
        for name in sorted(os.listdir(folder)):
            sub = os.path.join(folder, name)
            if os.path.isdir(sub):
                fails.append(message("FC-PR-ONE-NESTING-LEVEL", f"Found the folder {rel(sub)} inside a plan folder",
                                     "Plans nest one level only: wiki/plans/<slug>/<n>-<name>.md.", "a deeper tree hides slices from the main plan", "step-4-obey-the-file-rules"))
                continue
            if not name.endswith(".md") or is_test_list(name):
                continue
            if not SUB_PLAN_NAME_RE.match(name):
                fails.append(message("FC-PR-SUBPLAN-NAME", f"Found the sub-plan {rel(sub)} with a wrong name",
                                     "Name it <slice-number>-<slice-name>.md in kebab-case.", "the number gives the build order", "step-4-obey-the-file-rules"))
            if os.path.normpath(sub) not in linked:
                fails.append(message("FC-PR-MAIN-LINKS-SUBPLANS", f"Found {rel(sub)} not linked from {rel(main)}",
                                     "The main plan links every sub-plan.", "an unlinked slice is never built", "step-4-obey-the-file-rules"))
    return fails


def phase_sections(text):
    marks = [(m.group(1), m.start()) for m in PHASE_RE.finditer(text)]
    sections = {}
    for index, (phase, start) in enumerate(marks):
        end = marks[index + 1][1] if index + 1 < len(marks) else len(text)
        sections[phase] = text[start:end]
    return sections


def fenced_blocks(text):
    return re.findall(r"```\w*\n(.*?)```", text, re.S)


def check_plan_text(path, text):
    fails = []
    name = rel(path)
    non_ascii = [number for number, line in enumerate(text.splitlines(), 1) if any(ord(c) > 0x7F for c in line)]
    if non_ascii:
        fails.append(message("FC-PR-PLAN-ASCII", f"Found non-ASCII characters at {name}:{non_ascii[0]}",
                             "Plan files are ASCII only (0x00-0x7F): use --, ->, straight quotes.",
                             "the tooling that builds from the plan reads bytes, not glyphs", "step-4-obey-the-file-rules"))
    for number, line in enumerate(text.splitlines(), 1):
        if re.search(r"\bTBD\b|\bplaceholder\b", line, re.I) and "```" not in line:
            fails.append(message("FC-PR-NEVER-TBD", f"Found a placeholder at {name}:{number}",
                                 "Never write TBD, a placeholder, or a default you invented; ask, or record an open question.",
                                 "the tooling builds your guess and nobody chose it", "step-2-interview-the-user-until-nothing-is-missing"))
        if re.search(r"\bas discussed\b|\bwe agreed\b|\bthe approach we agreed\b", line, re.I):
            fails.append(message("FC-PR-NEVER-AS-DISCUSSED", f"Found a reference to the conversation at {name}:{number}",
                                 "Never write as discussed or the approach we agreed; what is not on the page does not exist.",
                                 "the tooling that builds from the plan never saw the conversation", "planning-rules"))
        if "Open question" in line and not OPEN_QUESTION_RE.search(line):
            fails.append(message("FC-PR-OPEN-QUESTION-FORM", f"Found an open question in the wrong form at {name}:{number}",
                                 "Write it as: Open question: <the question>. Options: <a> / <b>. Decided by: <who>.",
                                 "a question without options and an owner is never decided", "step-2-interview-the-user-until-nothing-is-missing"))
        if re.search(r"git checkout -b|\b(new|feature|topic) branch\b|\bbranch (named|split)\b", line, re.I):
            fails.append(message("FC-PR-NEVER-INVENT-BRANCH", f"Found a branch named or split at {name}:{number}",
                                 "Never invent a branch name and never plan a branch split; who lands what on which branch is decided later, by the user.",
                                 "branching is the user's call, not the plan's", "step-4-obey-the-file-rules"))
    return fails


def check_main_plan(path, text):
    fails = []
    name = rel(path)
    sections = phase_sections(text)
    for phase in "1234":
        body = sections.get(phase)
        if body is None or not body.split("\n", 1)[1].strip():
            fails.append(message("FC-PR-DROPPED-PHASE-HEADING", f"Found phase {phase} missing or empty in {name}",
                                 "A phase the user drops still gets its heading in the plan, with one line under it: Not requested.",
                                 "the reader must see the difference between left out on purpose and forgotten", "step-1-ask-which-phases-to-fill"))
    for number, line in enumerate(sections.get("1", "").splitlines(), 1):
        if INTERNALS_RE.search(line):
            fails.append(message("FC-PR-PHASE1-NO-INTERNALS", f"Found an internal (class name, bytecode term or JSON) in phase 1 of {name} (line {number} of the phase)",
                                 "Never write a class name, a bytecode term or JSON in phase 1.",
                                 "the user touches none of our internals", "phase-1----product-requirements"))
    for block in fenced_blocks(sections.get("3", "")):
        if BODY_LINE_RE.search(block):
            fails.append(message("FC-PR-PHASE3-REAL-SIGNATURES", f"Found a method body in a phase 3 code block of {name}",
                                 "Phase 3 gives real, copy-pasteable signatures and call-stack trees; never method bodies.",
                                 "writing the body is the tooling's job", "phase-3----program-design"))
    return fails


def check_sub_plan(path, text):
    missing = [s for s in SUB_PLAN_SECTIONS if s not in text]
    if not missing:
        return []
    return [message("FC-PR-SUBPLAN-FOUR-SECTIONS", f"Found sub-plan {rel(path)} without the section(s) {missing}",
                    "A sub-plan has exactly the four sections: The change / The tests that prove it / How a human sees it working / Depends on.",
                    "the four sections are what the tooling and the reviewer each need", "phase-4----vertical-slices")]


def check_use_case_count(main, folder):
    index = phase_sections(read(main)).get("4", "")
    listed = len(re.findall(r"^\d+\. \[", index, re.M))
    subs = len([n for n in os.listdir(folder) if n.endswith(".md") and not is_test_list(n)]) if os.path.isdir(folder) else 0
    if listed == subs:
        return []
    return [message("FC-PR-USECASE-COUNT-MATCHES", f"Found {listed} use case(s) listed in {rel(main)} but {subs} sub-plan file(s)",
                    "Use-case count equals sub-plan count; the main plan links every sub-plan.",
                    "one plan file holds exactly one use case", "step-3-count-the-use-cases-then-pick-the-files")]


def check_plan_rules():
    fails = []
    for path in plan_files():
        text = read(path)
        fails += check_plan_text(path, text)
        if os.path.dirname(path) == PLANS:
            fails += check_main_plan(path, text)
            fails += check_use_case_count(path, path[:-3])
        else:
            fails += check_sub_plan(path, text)
    return fails


def check_plans():
    if not os.path.isdir(PLANS):
        return []
    return check_plan_size_and_slices() + check_plan_layout() + check_plan_rules()


def main():
    plans = check_plans()
    print(f"[plans] {'OK' if not plans else f'FAIL ({len(plans)})'}")
    for f in plans:
        print(f"    - {f}")
    print(f"\n{'PASS' if not plans else 'FAIL'}: {len(plans)} problem(s)")
    return 0 if not plans else 1


if __name__ == "__main__":
    sys.exit(main())
