# Planning rules

- This file is the procedure for writing a plan.
- Read this before writing any plan. Do the steps in order. Never skip or reorder a step.
- **Who reads the plan.** A human reads it and decides yes or no, then hands it to tooling that
  writes the code. The tooling never saw your conversation.
- Two consequences, and every rule below comes from them:
  1. What is not on the page does not exist. Never write "as discussed" or "the approach we agreed".
  2. What you guessed gets built. Never guess -- ask (Step 2).

Detectors: `FC-PR-NEVER-AS-DISCUSSED`.

## Step 1. Ask which phases to fill

- Ask the user which of the four phases to fill, once, before writing anything.
  1. Product requirements
  2. System architecture
  3. Program design
  4. Vertical slices
- Settled when: the user has named the phases.
- Never decide this yourself. Never shorten a phase you were asked to fill.
- A phase the user drops still gets its heading in the plan, with one line under it: `Not requested.`
  The reader must see the difference between "left out on purpose" and "forgotten".

Detectors: `FC-PR-DROPPED-PHASE-HEADING`.

## Step 2. Interview the user until nothing is missing

- Take the checklist of the phase you are about to write (Step 5). Ask the user for every item
  not already supplied.
- How to ask:
  1. Ask one item. Wait for the answer. Write it down. Ask the next item.
  2. Batch only items that do not depend on each other. Never more than a handful at once.
  3. Before asking, search the repo and `git log`. Never ask what the code already answers.
  4. When the user has no preference, name the options, recommend one, let the user pick.
  5. Keep asking about the same item until the answer can be built from.

```text
Wrong (cannot be built from):
  "The report shows the bad methods."

Correct (can be built from):
  "One line per method, worst first: 'com.acme.Parser.parse(String)  CRAP 42.0  complexity 9
  coverage 12%'. Methods under the threshold are not listed. The exit code is 1 when any
  method is listed."
```

- Never write `TBD`, a placeholder, or a default you invented.
- When an answer will not come, write this line in the plan instead:

```text
Open question: <the question>. Options: <a> / <b>. Decided by: <who>.
```

- If you guess instead of asking, the tooling builds your guess, and nobody chose it.
- Repeat this step for each phase you write; it is not a one-time preamble.

Detectors: `FC-PR-NEVER-TBD`, `FC-PR-OPEN-QUESTION-FORM`.

## Step 3. Count the use cases, then pick the files

- A slice is one **use case** (list the methods above the threshold, fail the build on them), never a
  layer or a build stage.
- A **use case** is one complete thing a user can do, end to end.
- List the use cases. Count them.

```text
Feature "CRAP report" -> 3 use cases:
  1. See which methods exceed the threshold
  2. Fail the build when a method exceeds the threshold
  3. Read the report as an HTML page
```

- Count is 1 -> write one file:

```text
wiki/plans/<feature-slug>.md
```

- Count is more than 1 -> write one main plan plus one sub-plan per use case:

```text
wiki/plans/<feature-slug>.md                  <- main plan: phases 1-3, and phase 4 as an index
wiki/plans/<feature-slug>/1-<use-case>.md     <- one use case
wiki/plans/<feature-slug>/2-<use-case>.md     <- one use case
```

- Self-check: count the use cases, count the sub-plan files. They always match.
- **One plan file holds at most one use case.** These are NOT use cases:

```text
Wrong (layers -- nothing is usable until the last line lands):
  1. Read the .class files with ASM
  2. Read the jacoco.exec file
  3. Compute the CRAP value
  4. The Maven plugin goal

Wrong (build stages of ONE use case -- these are steps inside use case 1):
  1. The goal prints a hard-coded report
  2. The goal reads the real coverage
  3. The goal reads the real complexity

Wrong (the two halves of ONE use case -- setting the thing up, then using it):
  1. Configure the threshold in the pom
  2. Fail the build above the threshold

Correct (one use case per slice):
  1. See which methods exceed the threshold
  2. Fail the build when a method exceeds the threshold
  3. Read the report as an HTML page
```

- The mock-first order is how you build one slice; put it inside that slice's sub-plan, never let
  it become the slice list.
- Same for the setup half and the doing half: building the parameter before the check that uses it
  is how you build one slice, not how you split two.

### Find the use cases when the feature is not simple

Do this, in order:

1. Write Phase 1's "What is different afterwards" as one sentence: `<person> can now <finish a job>`.
2. That sentence is use case 1 -- the whole feature at its smallest: one module, one report format,
   every option left at its default, nothing optional built.
3. Ask what else the feature lets that person do that the smallest version does not. Each answer is
   one more use case.
4. Cut along what varies **for the person**: another kind of user (a developer at the terminal, a CI
   pipeline), another output, another build tool. Never along what varies **for the machine**: the
   reader exists, the parameter parses, the computation works.

- The build order is never the slice list -- it is the order inside use case 1.
- Phase 1 is where the bad split comes from. Its "What the user does, step by step" is a numbered
  list of one person's steps through one job -- adds the plugin, sets the threshold, runs the build,
  reads the output. Cutting that list in half hands you the setup half and the doing half, and both
  read like something a user does. Never slice along that list -- it is one use case, however many
  steps it has.

### Test every slice: ship it alone

- Apply this to each candidate slice before you write its file.

```text
Ship this slice. Ship nothing else from this plan. Assume the rest never ships.
Name the person, and the job they finish now that they could not finish before.
```

- The job must happen outside fast-crap: the developer saw the three worst methods of their module,
  the pipeline went red on an untested method, the reviewer opened the report from the build
  artifacts. Configuration that parses is not a job.

| The answer you write | Verdict |
|---|---|
| "A developer sees which methods of her module exceed the threshold." | Use case. |
| "A CI pipeline fails when a method's CRAP value is above 30." | Use case. |
| "A reviewer opens the report as an HTML page from the build artifacts." | Use case. |
| "The threshold parameter parses and reads back." | Build stage. Nobody's day changed. |
| "Everything is in place for the next slice." | Build stage. |
| "It does not print anything yet." | Build stage, and it says so itself. |
| "It makes the previous slice actually do something." | Build stage, and the two are one slice. |

- Two slices that only pass this test together are one slice. Merge them, put the build order
  inside the merged file.

### The worked pair

Right -- each line survives the ship-it-alone test on its own:

```text
Feature "CRAP report", sliced by what a person finishes:
  1. See which methods exceed the threshold          (a developer, at the terminal)
  2. Fail the build when a method exceeds it         (a CI pipeline)
  3. Read the report as an HTML page                 (a reviewer, from the build artifacts)
  4. Leave generated code out of the report          (a developer whose module has generated sources)
```

Wrong -- the two halves of one job, in use-case clothing:

```text
Feature "fail the build above a threshold", sliced wrongly:
  1. Set up the threshold parameter
  2. Fail the build above the threshold
```

- Its own sub-plans convict it. Slice 1 would say: "It does not fail anything yet." Slice 2 would
  say: "This slice is what makes the configured threshold actually do something." Ship slice 1
  alone and the pipeline has a parameter that parses and never turns red -- no job, no answer to
  the test.
- Its use cases were there to be found. Smallest first, then what else the person can do: fail the
  build on any method above the threshold; fail it only on methods changed in the branch; let a
  known-bad method through with an explicit baseline entry; fail on a module-wide average instead.

### Sanity signals

- Smells, not rules. A smell sends you back to the ship-it-alone test; it never decides on its own.

| Signal | What it usually means |
|---|---|
| A whole feature came out as two slices | You halved a lifecycle instead of listing jobs |
| One sub-plan is far thinner than its siblings | It carries a stage, not a job |
| A slice title pairs "set up" with a later "use" | The two are one use case |

- Never use character count as the test -- a short slice that passes ship-it-alone is a slice; a
  long one that fails it is still a build stage.
- `scripts/check-wiki-docs.py` fails a file with more than one heading starting "Slice".
  The pre-commit hook runs it when `wiki/` changes.

Detectors: `FC-PR-USECASE-COUNT-MATCHES`, `FC-PR-ONE-SLICE-PER-FILE`.

## Step 4. Obey the file rules

| Rule | Do this |
|---|---|
| Location | `wiki/plans/<feature-slug>.md`; sub-plans in `wiki/plans/<feature-slug>/` |
| Sub-plan name | `<slice-number>-<slice-name>.md`, e.g. `1-list-worst-methods.md` |
| Slug | kebab-case, the feature name. Not a date. Not a ticket id. |
| Links | The main plan links every sub-plan in its folder |
| Nesting | One level only. No folder inside `wiki/plans/<feature-slug>/` |
| Size | 20000 characters maximum, per file |
| Characters | ASCII only (`0x00`-`0x7F`). Use `--`, `->`, straight quotes |
| Shipped plans | Move a delivered plan to `wiki/plans/done/`; the checker leaves it alone |
| Not this | Never put user documentation here. That belongs in the README |

- At 20000 characters: move the next use case into its own sub-plan and link it. Never delete
  diagrams to fit; never compress prose into shorthand.
- Never invent a branch name or plan a branch split. A slice touches the library and the Maven
  plugin, and that is correct -- who lands what on which branch is decided later, by the user.
- `scripts/check-wiki-docs.py` fails on every row of that table except the last two.

Detectors: `FC-PR-PLAN-ASCII`, `FC-PR-PLAN-SIZE`, `FC-PR-SUBPLAN-NAME`, `FC-PR-MAIN-LINKS-SUBPLANS`,
`FC-PR-ONE-NESTING-LEVEL`, `FC-PR-MAIN-PLAN-EXISTS`, `FC-PR-NEVER-INVENT-BRANCH`.

## Step 5. Write each phase

- Write only the phases from Step 1. Interview first (Step 2), then write.
- Before putting a feature in the plan, walk the minimalism ladder in `CLAUDE.md`. Never plan a
  speculative feature -- the cheapest plan is the one that drops the part nobody asked for.

### Phase 1 -- Product requirements

- Write what the user touches. Everything the user touches.

1. The problem, in the user's words. What they cannot do today.
2. Who uses fast-crap: Java developers and CI pipelines.
3. Every command-line flag, Maven parameter, output line, file and exit code the user meets, in the
   order they meet them.
4. The unhappy paths the user can reach: no `.class` files found, no `jacoco.exec`, an unreadable
   file, a threshold nobody can parse.
5. What is different afterwards, seen from the user's chair.
6. What is out of scope.
7. A mock-up for anything the user sees that does not exist yet: the exact console output or the
   report page.

- Use the user's words: "method", "coverage", "threshold", "build". Never "visitor", "bytecode
  frame", "probe array".
- Never write a class name, a method name or JSON in this phase.

```text
Wrong (our internals; the user touches none of it):
  Adds a CoverageReader that maps the exec file's probe arrays onto MethodNode instances.

Correct (what the developer sees and does):
  After "mvn verify", the build prints the ten worst methods, one line each, worst first:
  "Parser.parse(String)  CRAP 42.0  complexity 9  coverage 12%". The developer checks this list
  before opening a pull request. Today she has to read the coverage report method by method.
  The list is text only; the build does not fail.
```

Detectors: `FC-PR-PHASE1-NO-INTERNALS`.

### Phase 2 -- System architecture

1. One Mermaid sequence diagram per interaction that crosses a boundary (CLI -> library, Maven
   plugin -> library, library -> file system). One diagram per flow, never one giant diagram.
2. Each command-line flag / Maven parameter / file format written out: name, type, default,
   required or not, and what happens on a bad value. For each file the tool reads or writes: its
   path rule, its layout, and what is in every field.
3. Data: the `.class` and `jacoco.exec` inputs read, the report written, the exit codes.
4. External systems: what happens when an input is missing, truncated, built by another JDK
   version, or does not match its `.class` file.

- Never write class layout, method names or call order here -- that is Phase 3.

### Phase 3 -- Program design

1. Real type and method signatures for the key new functions. Copy-pasteable, not descriptions.
2. A call-stack tree for every control-flow change. Use diff syntax for what changes:

   ```diff
     CommandRun.run(args, out, err)
       CrapScoring.score(request)
   +     ExecCoverage.load(execFiles).analyze(classes) -> List<IClassCoverage>
   +   Reports.consoleLines(result, files, mode) -> List<String>
   -   result.print(out)
   ```

3. A file-tree diff for every file added, moved or deleted:

   ```diff
     fast-crap-cli/src/main/java/tech/konnek/fastcrap/modules/
       scoring/internal/
   +     ExecCoverage.java
       reports/internal/html/
   +     HtmlReportFile.java
   ```

4. The seams: which interface, where its implementation lives, where each invariant is enforced.
   Rules: `SOLID.md`.
5. Alternatives considered, one or two sentences each, and why this one won.

- Never write method bodies -- stop at signatures and control flow. Writing the body is the
  tooling's job.

Detectors: `FC-PR-PHASE3-REAL-SIGNATURES`.

### Phase 4 -- Vertical slices

- In the **main plan**, phase 4 is an index: one numbered line per use case, each linking to its
  sub-plan:

````markdown
## 4. Vertical slices

1. [See which methods exceed the threshold](crap-report/1-list-worst-methods.md)
2. [Fail the build when a method exceeds the threshold](crap-report/2-fail-the-build.md)
3. [Read the report as an HTML page](crap-report/3-html-report.md)
````

- Each line names the use case from the user's side. Never a layer name ("the coverage reader"), a
  build step ("wire up the mock"), or a lifecycle stage ("set up an X", followed by "use the X").
- Put every line through the ship-it-alone test in Step 3 before writing this index. A line that
  cannot name the person and the job belongs to the line below it.
- In each **sub-plan**, write one use case under one `# Slice <n> -- <use case>` title:
  1. The change: which files, which Phase 3 signatures.
  2. The tests that prove it, named. Every change carries tests (`CLAUDE.md`).
  3. How a human sees it working: the exact command. It ends with the job done: the list of worst
     methods on the terminal, the red build, the report page open in the browser. A path ending by
     parsing a parameter and printing it back describes a build stage, not a use case.
  4. What it depends on: name the earlier slice whose work this one reuses. A dependency is reuse.
     "Nothing depends on this slice" is a fine sentence to be able to write.

```text
Wrong (in "Depends on" -- this sentence means the two are one use case, so merge them):
  Slice 1 -- the threshold parameter and its parser come from there. This slice is what makes
  a configured threshold actually do something.

Correct (reuse, and the limit of it):
  Slice 3: there is no HTML page until the worst methods can be listed, and this slice reuses
  slice 1's ranked list and writes it as a table instead of lines.
```

- The title is the only heading in the file that starts with "Slice". A second one fails the checker.

Detectors: `FC-PR-SUBPLAN-FOUR-SECTIONS`.

## Step 6. Use the right form

- Show it, do not describe it.

| The plan covers | Write this |
|---|---|
| An interaction crossing a boundary | Mermaid sequence diagram |
| A control-flow change | Call-stack tree, diff syntax |
| Files added, moved, deleted | File-tree diff |
| Key new functions and types | Real type and method signatures |
| A flag, a parameter or a file format | The written-out shape, per bad value |
| Anything the user sees | The exact console output or a mock-up of the report |
| A choice with more than one answer | The alternatives, and why this one |

- A paragraph where one of these fits means the plan is not finished.

## Step 7. Check the plan, then hand it over

- Check each line. Any "no" means the plan is not ready.

1. The user was asked which phases to fill. Every requested phase is written. Every dropped phase
   has its heading and `Not requested.`
2. Every detail came from the user or from the repo. Nothing was invented.
3. Phase 1 lists every flag, parameter, output line, file and exit code the user touches, in the
   user's words, with no internals.
4. Every boundary-crossing interaction has a diagram. Every flag, parameter and file format has its
   written-out shape.
5. Every key function has a real signature. Every control-flow change has a call-stack tree. Every
   file change has a file-tree diff.
6. Every slice passes the ship-it-alone test in Step 3: shipped by itself, with nothing else from
   this plan, it finishes a named job for a named person. No layers, build stages, or lifecycle
   halves. No "Depends on" saying an earlier slice does not work without this one.
7. Nothing on the page depends on the conversation.
8. No open question is left that would change the shape of the work.
9. `python3 scripts/check-wiki-docs.py` prints PASS -- the check for placeholders, ASCII,
   the 20000-character limit, sub-plan naming and links, and use-case count against sub-plan count.
   It cannot judge items 2, 3 and 6; check those by eye.

## Skeletons

Main plan, `wiki/plans/<feature-slug>.md`:

````markdown
# <Feature name>

Phases filled in this plan: <the ones the user asked for>.

## 1. Product requirements
### The problem
### Who has it
### What the user does, step by step
### What is different afterwards
### Out of scope
### Mock-up

## 2. System architecture
### Flow
### Contracts
### Data
### External systems

## 3. Program design
### Signatures
### Call stack
### File tree
### Seams
### Alternatives considered

## 4. Vertical slices
1. [<use case 1, from the user's side>](<feature-slug>/1-<use-case>.md)
2. [<use case 2, from the user's side>](<feature-slug>/2-<use-case>.md)
````

Sub-plan, `wiki/plans/<feature-slug>/<n>-<use-case>.md`:

````markdown
# Slice <n> -- <the use case, from the user's side>

Part of [<feature name>](../<feature-slug>.md).

## The change
## The tests that prove it
## How a human sees it working
## Depends on
````
