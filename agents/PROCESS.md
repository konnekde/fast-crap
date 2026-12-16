# Working process -- git, bash, reviews, notes

- This file is the full picture for git, bash, reviews and notes -- why each rule exists, not just
  what it is.

## Reviews & questions

- **Present review findings as a per-finding interview.** After any code review, run batched
  `AskUserQuestion` rounds -- one decision per finding, applying each approved fix as it is approved.
  - Never a single bundled fix-vs-report prompt.
  - This **overrides** a review skill's aggregate-prompt step.
- **Order every interview by importance, then unclarity.** Review findings, open-topic picks and their
  resolutions are asked most important first -- plan gaps only the user can settle, security and
  behaviour changes, the most unclear -- and wording or cosmetic items last; the same order inside a
  round and across rounds. The user decides the big questions while attention is fresh, and a late
  "skip" costs the least.
- **Run review and plan-review subagents on `opus`**, never the model-resolver's cheaper default
  tier -- the cheap tier misses the findings these agents exist to catch.
- **Search before you ask.** Before asking the user a question, verify the repo, git history or a
  broader search cannot answer it. A question answerable from the workspace is premature.
- **Test a doc claim before citing it as a blocker.** Before raising a repo doc as the reason a
  user's proposal will not work, test the claim -- if cheap, run it and cite the measured output, not
  the doc.
  - Docs go stale; a measured result beats a quotation.
  - Fix the stale doc in the same change.
- **Recommend the fix that leaves the problem gone.** When one option removes the cause in this
  change (move it where it belongs, replace the duplicate by composition, name the key as a record)
  and another defers it, documents an exemption, or keeps it "because it is small", recommend the
  removal; offer the deferral second. Size is a cost to state, not a reason to recommend leaving it.

## Code search runs on Sonnet

- The main session does not search the code itself.
  - A Grep, a Glob, or a tree search through Bash (`rg`, `git grep`, `grep -r`, `find`) is handed to
    an Explore subagent launched with `model: sonnet`; the Agent tool returns that subagent's report
    to the agent that asked.
  - Inside a subagent the search runs directly -- that agent is the searcher, and most subagents
    can't spawn another.
  - A Bash `grep` over one named file or over piped output is a lookup, not a code search, and stays
    direct.

## Git

- **The branch name comes from the user.** Ask which branch the changes should go on before
  committing, branching, or pushing.
  - When HEAD is already a feature branch, offer it as the first, recommended option instead of an
    open-ended question -- still a decision, but one click rather than typing.
- **Only run git commands when the user explicitly asks.** Otherwise the user manages git manually.
- Ask for explicit go-ahead before **every** commit, each time.
  - A prior "commit and continue" (or "commit, push and start the next") authorizes only that one
    commit -- never standing authorization for the next slice. Finish the work, run the gates,
    report the result, then ask.
  - **Exception:** when the user enumerates a series of commits up front ("implement all slices,
    commit each individual slice"), that is explicit per-slice authorization conditional on green
    gates -- don't stop between slices; log the standing approval in the dissent log.
- **Feature branch: push first, full gates after.**
  - When asked to commit and push on a feature branch, commit and push first, then check the GitHub
    Actions run, which executes the full `mvn verify`.
  - Gating the push on a full local `mvn verify` applies only to `main`.
- **"Was removed at one point" means search the history.** Use `git log -S` and `git log --follow`,
  never just the branch diff. "Not in the diff" is not "was never there".
- **Run the quality gates locally before committing Java changes** -- at minimum the tests of the
  module you touched (`mvn -pl <module> test`); the full gate is `mvn verify`, which is what CI runs.
- CI scores fast-crap with fast-crap at threshold 6; a method above 6 fails the pull request.
- **Commit messages follow [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/)**.
  - A breaking change (`type!:` or a `BREAKING CHANGE:` footer) is a major release and needs the
    user's explicit confirmation first; every push to `main` with a `feat`, `fix`, `perf` or `revert`
    commit is released to Maven Central.
  - Full type-to-version mapping: [`RELEASE.md`](RELEASE.md).

### The pre-commit hook

- `.githooks/pre-commit` runs each check only when files it covers are staged. It is versioned, so
  activate it once per clone:

  ```text
  git config core.hooksPath .githooks
  ```

  | Staged | Runs | Tool, pinned to one exact version |
  |---|---|---|
  | `wiki/` | `python3 scripts/check-wiki-docs.py` (the plan files) | the script |
  | a `pom.xml` | `mvn -B -q -ntp validate` (`banDynamicVersions` and `requirePluginVersions` in every module) | `maven-enforcer-plugin`, pinned in the root `pom.xml`; `mvn verify` and CI run it too |
  | a `package.json` | `npx --yes syncpack@<version> lint` (exact npm versions, no range; config `.syncpackrc.json`) | `syncpack`, version in the hook |
  | a file under `.github/workflows/` | `zizmor --offline --no-progress .github/workflows/` (every `uses:` pinned to a full commit SHA; only the `unpinned-uses` audit is on, config `.github/zizmor.yml`), then `python3 scripts/check-pinned-versions.py` (`java-version`, `node-version`, `python-version` must be one exact version) | `zizmor`, version in the hook |

- A missing tool fails the hook with a one-line install hint; it never skips silently. `zizmor` is
  installed once per machine (`pipx install zizmor==<version>`); `mvn` and `npx` come with Maven and
  Node.js. The hook checks the working tree, not the staged blobs.
- The pins are one rule, **Pin every dependency to one exact version** in `CLAUDE.md`. The tools do not
  see a version range on a Maven plugin or inside a plugin's own `<dependencies>`, or `3.x` and git URLs
  in a `package.json`; review those by hand.

- `.githooks/commit-msg` deletes AI co-author attribution from every commit message
  (`Co-Authored-By: Claude...`/`...Anthropic`, "Generated with [Claude Code]", `Claude-Session:`).
  No commit here carries such attribution; write none in the first place.
- **Caveat:** `core.hooksPath` replaces any hooks directory configured elsewhere, so a global hook
  stops running in this checkout once the local path is set; `.githooks/commit-msg` covers the
  attribution rule for that case. CI runs the plan check too.
- Bypass only with `SKIP=docs git commit ...` (the plan lint) or `SKIP=pins git commit ...` (all the
  pinned-version checks), and only with the user's say-so.

## Bash

- **Avoid compound commands.** Never chain with `&&` or `;` -- run each separately so it's clear which
  one failed.
- **Run Maven from the repo root** (where the parent `pom.xml` is) and select modules with `-pl`;
  from a subdirectory Maven builds only that module without the reactor.
- **`tee` is pre-approved** -- no need to ask before piping a command's output through it.
- **Run the command the user named.** When they say `mvn verify`, run *that command* -- never
  substitute a hand-rolled `-Dtest=...` selection, however well targeted it looks.
  - The named command is the project's own gated set; a private selection matches neither CI nor
    what the user asked to see.
  - If it doesn't cover something the change needs, say so in one line **after** reporting its
    result -- never pre-empt it with a different run.
- **Never use `sed -i` on symlinks** -- it replaces the symlink with a regular file. Edit the target
  file directly.
- **Edit source files with the `Edit` tool.** An inline `python3 - <<'PY'` or `sed` rewrite is for
  generated or bulk content, and what it wrote is read back from disk before the edit counts as done.
  `Edit` refuses the mismatch instead of reporting success over it.
- **Never wait by polling** -- no `sleep N; <cmd>` chains, no `while`/`until`/`for` loop around
  `sleep` or around a bare process check (`pgrep`/`pidof`/`ps | grep`), and no `tail --pid=`/`tail -f`
  used to wait for a process directly.
  - Start the long job with `run_in_background` then stop: its completion notification **is** the
    wait.
  - Do not also arm a `Monitor` for it -- a `tail -f` monitor never exits on its own.
- **Never start a build while one is running** -- a second concurrent build oversubscribes the CPU
  and slows both; parallel Maven runs clobber `target/classes`.

## Working artifacts (`.local/`)

- Working artifacts go to `.local/` (gitignored): mockups, scratch markdown, implementation and
  refinement plans, issue drafts, and the review-skill `/specs` and `/plan` outputs.
- Never `.claude/instructions/`, and never the repo paths a plan or build skill auto-discovers
  (`docs/specs/`, `plans/`) -- pass the `.local/` path explicitly instead.
- Separate from `wiki/plans/`, where a **handed-over** plan lives (see
  [`PLANNING_RULES.md`](PLANNING_RULES.md)).

## Dissent log

- Whenever we dissent -- you proposed one thing and the user requested a different outcome -- append
  an entry to `.local/dissent/DISSENT_0.md` describing:

1. The exact input the user gave -- **quote it verbatim**.
2. What you understood by it: the interpretation that led to your proposal.
3. What you proposed.
4. Where the two of you differed.
5. The user's requested outcome -- the outcome actually followed.

- Log only a real divergence: the user chose something other than your proposal or recommended
  option. A recommendation taken is not logged.
- Create the file if it does not exist.
- `DISSENT_0.md` is always the active file you write new entries to.
  - Before appending, if it already holds more than 10 entries, archive its current contents into a
    new `.local/dissent/DISSENT_<N>.md` (the next unused integer N, counting up from 1), then reset
    `DISSENT_0.md` to empty and append the new entry there.
  - So `DISSENT_0.md` holds at most the latest batch (<= 10 entries) plus the entry being added;
    older batches live in `DISSENT_1.md`, `DISSENT_2.md`, and so on.
