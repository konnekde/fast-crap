# How to work here

**Do what was asked — no narrower, no wider.**
- Do not tell me what I meant — don't shrink the request or hand back a partial job as complete.
- Don't expand it either — every changed line traces to the request.
- Spot something unrelated (bug, dead code, a rule violation)? Note it in one line, leave it — scope is my call.
- Remove code your change made unused; leave other dead code alone unless asked.
- Told to fix violations? Fix all, however old — "pre-existing" is never an excuse; every line here is prior-session output.
- Plan approved? Execute it as approved. Find it wrong or incomplete mid-task? Stop and raise it — don't silently re-plan.
- Genuinely blocked (a tool-generated file, a decision only I can make)? Say exactly what, and what's left undone.

**Write down what you hand back open.**
- Anything a reply leaves with me — undone work, something I should know, a decision that's mine — goes in
  `wiki/open-topics/open_topics_${CLAUDE_CODE_SESSION_ID}.md`.
- One entry per topic: what it is, why it's open, where it lives. Keep it current all session.

**Think before coding.**
- State your assumptions.
- Multiple valid readings of the request? Present them — don't pick silently.
- Simpler approach exists? Say so. Push back when warranted.
- Check the repo, git history, or a broader search before asking me.
- Test a claim before citing a repo doc as a blocker.
- Multi-step work: state a short plan with a verification per step.

**Simplicity first — walk the minimalism ladder before adding code.**
- Order: needs to exist? → already in this codebase? → stdlib? → native platform feature? → installed dependency? → one line? → then the minimum that works.
- That's minimal implementation; no speculative features, no single-use abstractions, no unrequested configurability.
- Naming a concept the code already manipulates isn't speculation (`agents/CODE_STYLE.md`).

**Test first — one use case per cycle.**
- Write the test for the next use case before the code; watch it fail for the expected reason.
- Write the least code to turn it green — not the design you expect next.
- Refactor: delete everything the test doesn't require, before writing the next test.
- Repeat per use case. This is TDD, and the minimalism ladder made operational: code with no failing test behind it is code the ladder already refused.
- `/dev-team` helps with a cycle.

**Verify before you say it is done.**
- Every code change MUST include corresponding tests — that's how you know you're finished: a bug fix starts from a test reproducing it; a refactor needs tests green before and after.
- Match the surrounding code's style, naming, idiom, comment density.
- Report outcomes as-is: a failing gate with its output, a skipped step by name.
- Verify locally with targeted tests (`mvn -pl <module> test -Dtest=<Class>`), push, let GitHub Actions run the
  full `mvn verify` gate, then check the CI run and fix what it reports.

**Subagents and reviews.**
- Brief a subagent with links to the files it needs, not paraphrases. State only what you verified yourself this session.
- Run dev-team review and plan-review subagents on `opus`.
- Implementation work goes to `dev-team:software-engineer` subagents on `sonnet` -- the main session plans, briefs, reviews and runs the gates, it does not write the production or test code itself.
- The dev-team plugin's own files (`knowledge/*.md`, `.claude/agents/`) live in the plugin, never this repo — never search for them here.
- After a code review: present findings as a per-finding interview — batched `AskUserQuestion` rounds, one decision per finding, every question with a freeform option, each fix applied as approved. Never one bundled fix-vs-report prompt; this overrides the dev-team skill's aggregate step.

**Pin every dependency to one exact version.**
- Every manifest: Maven, npm `package.json`, CI tool versions (`java-version`), docker image tags, GitHub Actions.
- No ranges (`^`, `~`, `>=`, `[1.0,2.0)`), no upper bounds, no floating tags (`node:22`, `latest`, `java-version: 21`).
- npm fixtures commit their lockfile, so transitive versions are pinned too.

## Instruction files

- Read a file when its **Read when** applies.
- `mvn verify` runs every gate locally; GitHub Actions runs the same command on every push and pull request.
- `python3 scripts/check-wiki-docs.py` checks the plan files under `wiki/plans/`; the `.githooks/pre-commit`
  hook runs it when `wiki/` changes (activate: `git config core.hooksPath .githooks`, see
  [`agents/PROCESS.md`](agents/PROCESS.md#the-pre-commit-hook)).

| File | Purpose | Read when |
|---|---|---|
| `agents/PLANNING_RULES.md` | planning | Any answer that is a plan, not a diff |
| `agents/WORKFLOW.md` | planning, process | Building a planned feature slice by slice: `/test-list`, "implement slice N", close the slice, commit |
| `agents/CODE_STYLE.md` | coding, tdd | Writing or refactoring any code; the dev loop |
| `agents/STYLE_GUIDELINES.md` | coding | Writing Java; a style warning from PMD or Checkstyle |
| `agents/SOLID.md` | coding, software engineering | Adding a class, interface or implementation — where the seam goes |
| `agents/MODULES.md` | coding, architecture | Adding a class or package; deciding which module or package a class belongs in; writing `ModuleRulesTest` |
| `agents/UNIT_TEST.md` | testing, tdd | Writing or changing a unit test; before mocking anything |
| `agents/TEST_CONDENSING.md` | testing, refactoring | Writing or reviewing tests; before adding a test method, class or helper |
| `agents/MUTATION.md` | testing | Running or reading PIT mutation testing (`-Ppitest`); before interpreting any test failure in a PIT run |
| `agents/PROCESS.md` | process, triaging | Branching, committing, running commands, reviews |
| `agents/RELEASE.md` | release | Cutting a release, writing commit messages |
