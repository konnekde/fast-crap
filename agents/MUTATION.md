# Mutation Testing

- How mutation testing works, how PIT runs it on this codebase, and how to read what it reports. This
  file is what an agent must understand before it interprets a single failing test in a PIT run.
- Source of the concepts: [Mutation testing (Wikipedia)](https://en.wikipedia.org/wiki/Mutation_testing).

## What mutation testing is

- Mutation testing measures how good the **tests** are, not the code. It plants a small fault in the production code,
  reruns the tests, and checks whether one of them fails.
- Each faulty copy is a **mutant**. A **mutation operator** is the rule that made it: `>` becomes `>=`, `+` becomes
  `-`, a condition is negated, a return value is replaced by `null` or an empty value, a void call is removed.
- A mutant is **killed** when a test fails on it: the tests noticed the fault. It **survives** when every test still
  passes: there is a behaviour the tests do not pin down.
- **Mutation score** = killed mutants / all mutants.
- A test only kills a mutant when three things hold (the RIP model): it **r**eaches the mutated line, the mutation
  **i**nfects the program state, and the difference **p**ropagates to something the test asserts. Line coverage only
  proves the first. That gap is why a suite with high coverage can still let mutants survive.
- **Equivalent mutants** change the code without changing its behaviour (e.g. a mutated bound a loop never reaches).
  No test can kill them. A survivor is a lead to check, not proof of a missing test.
- It rests on two hypotheses:
  - **Competent programmer:** real bugs are small deviations from correct code, which is what mutants imitate.
  - **Coupling effect:** tests that catch simple faults also catch the larger faults built from them.
- The cost is the catch: every mutant means rerunning tests. fast-crap's unit tests are fast, so a full run is
  minutes, not hours; an integration test that runs a whole Maven build per mutant is not.

## How PIT runs it here

PIT is configured in a Maven profile named `pitest` in the root `pom.xml` and is never part of the default
`mvn verify`. Run it on demand:

```text
mvn -Ppitest org.pitest:pitest-maven:mutationCoverage
mvn -Ppitest org.pitest:pitest-maven:mutationCoverage -pl fast-crap-cli
```

The report lands in `<module>/target/pit-reports/`. The profile uses the JUnit 5 plugin
(`pitest-junit5-plugin`), targets the production packages only and runs unit tests only (integration tests
named `*IT` are excluded).

PIT works in two phases. Know which phase a log line belongs to before you act on it.

| Phase | What PIT does | Log markers |
|---|---|---|
| 1. Coverage | Runs every target test **once against the unmutated code**, to map tests to lines | starts at `Sending N test classes to minion`, ends at `Created N mutation test units` |
| 2. Mutation | Plants one mutant at a time and reruns only the tests covering that line. `threads` minions work side by side, one unit (roughly one class's mutants) each | the per-mutator `KILLED ... SURVIVED ...` blocks and the `Statistics` summary at the end |

- Phase 1 runs the whole target suite whatever `targetClasses` scope is given.
- Phase 2 parallelism is per unit. More `threads` than units gains nothing, and the slowest unit sets the end time.

## A failing test: broken suite or killed mutant?

| Where it shows | What it means | What to do |
|---|---|---|
| Phase 1: `X did not pass without mutation`, `Tests failing without mutation` | The test fails on the **original** code. The suite or its environment is broken under PIT. It is never a mutant. | Diagnose it like any failing test. Does it pass under `mvn verify`? If yes, compare what differs under PIT: system properties, `jvmArgs`, classpath, test order in one JVM, another Maven run sharing the checkout. |
| Phase 2: a test fails on a mutant | That is the purpose: the mutant is **killed** | Nothing. Count it. |
| Phase 2: a test fails for an environmental reason (a file that is missing, a temp directory that vanished) | PIT still records the mutant as **killed**. This is a **false kill**, which inflates the score. | Grep the verbose minion output (`-Dverbose=true`) for these errors and report them. Fix the environment, not the tests. |

## What the PIT FAQ adds

From the [PIT FAQ](https://pitest.org/faq/):

- **Green normally, red under PIT**: PIT picks up tests the normal run excludes, system properties are not set in
  PIT's config, reflection meets PIT's synthetic fields, or tests hide an order dependency.
- **Timeouts**: a mutant times out after `normal time x timeoutFactor + timeoutConstant`. A mutant that turns a
  loop into an endless one is TIMED_OUT, which counts as killed.
- **Test selection**: PIT runs only the tests that cover the mutated line, fastest first. A mutant on an uncovered
  line costs nothing; it is NO_COVERAGE at once.
- **Static initializers and enums** run once per JVM, so PIT can neither target nor insert mutants there reliably,
  and those results vary.
- **Deterministic**: the same input gives the same mutants. Differences between runs come from timeouts and static
  initializers.
- **Mutator groups**: `DEFAULTS`, `STRONGER`, `ALL`, e.g. `<mutators><mutator>STRONGER</mutator></mutators>`.
- **Slow runs**: more `threads`, a narrower `targetClasses`, fewer mutations per class, or incremental analysis
  (`withHistory`).
- **Safe**: mutants live only in memory and are never written to `target/`.

## Reading the summary

| Outcome | Meaning | Counted as killed by PIT? |
|---|---|---|
| KILLED | A covering test failed on the mutant | yes |
| SURVIVED | Every covering test passed despite the fault | no |
| NO_COVERAGE | No test reaches the mutated line | no |
| TIMED_OUT | The mutant made a test exceed the timeout (e.g. an endless loop) | **yes** |
| MEMORY_ERROR | PIT's watchdog stopped the minion: a JVM memory pool reached 90% of its own max. Not a real `OutOfMemoryError` (that is RUN_ERROR). | **yes** |
| RUN_ERROR | The minion crashed | **yes** |
| NON_VIABLE | The mutant was invalid bytecode | **yes** |
| EQUIVALENT | A plugin marked the mutant as behaving like the original | **yes** |

- PIT's `Generated N mutations Killed M (x%)` lumps every "yes" row together. Always report them separately. Sum
  the per-mutator lines, e.g. 100 "killed" in a trial were 91 KILLED and 9 MEMORY_ERROR.
- **Test strength** is killed / covered mutants: it leaves out NO_COVERAGE, so it rates the tests that do run.

## Rules for agents

- Do not change production code or tests to kill a mutant or to raise the score unless the user asked for it.
  Reporting survivors is the default.
- Never treat a phase-1 failure as a mutation result. PIT stopped before mutating anything.
- Report which phase a failure came from, and the outcomes per category, never only PIT's percentage.
- One PIT run per checkout at a time. Two Maven runs on one `target/` break each other's tests.
