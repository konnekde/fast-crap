# Workflow -- building a feature slice by slice

- How a feature goes from idea to merged code here: one plan, vertical slices, and per slice the
  same three steps.
- The rules each step leans on live in their own files (linked); this file is the order.

## 0. Plan the feature (once)

1. `/plan <idea>` -- interview, then the plan in `wiki/plans/<name>.md` with one slice file per use
   case in `wiki/plans/<name>/N-<slug>.md` ([`PLANNING_RULES.md`](PLANNING_RULES.md): four phases,
   ASCII, every file <= 20000 chars).
2. Plan review: a review agent on `opus` against the simplification rules; each finding goes
   through the per-finding interview ([`PROCESS.md`](PROCESS.md#reviews--questions)).
3. Things the plan leaves out (out of scope, follow-up work) become GitHub issue drafts in
   `.local/issue_<short_description>.md`; the user files them.

## Per slice: three steps

Run them in order for slice 1, then 2, and so on. The user may queue the next one while one runs.

### 1. `/test-list <plan>.md slice N`

- Writes a `## Slice N` section in `wiki/plans/<name>/test-list.md`: tracer bullet first, one
  behaviour per line, `(likely green)` and `(gap)` marked, in the user's words with every quoted
  text verbatim.
- The checker `scripts/check-wiki-docs.py` leaves `test-list.md` and `<n>-<slug>-test-list.md`
  alone; they are no plans.
- Two review agents on `opus` read it (one on coverage, one on negative paths and whether each test
  line can observe its scenario). Their findings, merged, go through the per-finding interview,
  most important and most unclear first, wording last; plan gaps get a decision from the user,
  recorded with the date.
- The plan is never edited to fit the list: what the plan gets wrong waits for step 3.

### 2. "implement slice N"

- One implementation agent on `sonnet`, briefed with links (CLAUDE.md, the slice, the test-list
  section, the `agents/*.md` docs the change needs). It walks the section top to bottom, one
  RED -> GREEN -> REFACTOR cycle per line ([`CODE_STYLE.md`](CODE_STYLE.md)), ticks each line, and
  verifies with targeted runs of the tests it touched (`mvn -pl <module> test -Dtest=<Class>`).
  CI runs the full `mvn verify` gate after the push.
- The test list's review decisions win over the slice text; anything else the slice gets wrong is
  skipped and reported, never silently re-planned. No plan edits, no commit.
- The main session checks the claims itself: the ticks, the changed files, the targeted runs.

### 3. Close the slice

- Collect what the slice left open (open-topics rows, `(gap)` lines, the agent's deviations and
  questions, plan text that no longer matches the code), ask which to solve -- **unpicked items are
  discarded** -- then one decision per picked item.
- Fixes: code through an implementation agent (test first, a ticked follow-up section in the test
  list, targeted test runs); plan text by the main session (the slice describes what was built, its
  tests section points at the test list, a "Decided during slice N" list in the main plan).
- Then one agent carries the slice into the later slices: real names, existing helpers, chosen
  mechanisms and the user's decisions -- never their scope, texts or order.

### Then: commit and push

- Commit messages follow [`RELEASE.md`](RELEASE.md): `feat:` for a slice's code, `chore:` for
  plan-only changes; the user confirms the prefix. "When done, commit push" is that confirmation in
  advance: commit once the last code agent's targeted runs passed and the main session checked
  them. After the push, check the GitHub Actions run and fix what it reports.
- Stage named paths, never logs or `.local/`; fetch first, and if the remote branch was rebased
  onto `main`, compare with `git range-diff` and rebase only the new commits on top before pushing.

## The chain, and queued requests

- One slice runs as a chain: `/test-list` -> interview -> "implement slice N" -> close the slice
  (interviews, fixes, carry into later slices) -> "commit push" -> the next slice's `/test-list`.
  The user may queue any later link ("when done ... commit push, then start slice N+1"); each
  queued link starts only when the one before is verified.
- **Interviews always stop the chain** and wait for the user; nothing in it decides for them.
- Interview order everywhere: most important and most unclear first -- plan gaps, security,
  behaviour -- wording last ([`PROCESS.md`](PROCESS.md#reviews--questions)).
- One code agent at a time on the branch; work that touches the same files waits for the agent
  before it. Plan text runs in parallel in the main session, except files an agent is appending to
  (`test-list.md`), which wait until it is done.
- An open-topics walkthrough between slices follows the same shape as step 3: pick (unpicked items
  are discarded), decide, fix.

## Throughout

- Everything handed back open goes into `wiki/open-topics/open_topics_${CLAUDE_CODE_SESSION_ID}.md`
  and is kept current; settled and discarded rows leave it.
- User decisions are written down with their date where they change the plan.
- Code search in the main session goes to an `Explore` agent on `sonnet`
  ([`PROCESS.md`](PROCESS.md#code-search-runs-on-sonnet)); source files are written with Write/Edit,
  not the shell.
