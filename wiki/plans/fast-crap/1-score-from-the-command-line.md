# Slice 1 -- Score a project's methods from the command line

Part of [fast-crap](../fast-crap.md).

A Java 21+ developer runs one command on their compiled classes and their `jacoco.exec` and sees
which methods are above the threshold, worst first, with an exit code a script can act on. This is
the whole tool at its smallest: one class directory, one coverage file, instruction coverage, the
console summary only.

## The change

Build order inside this slice:

1. **Repository and build.** Parent `pom.xml` (`tech.konnek.fast-crap:fast-crap-parent`, Java
   release 21, UTF-8) with the module `fast-crap-cli`. Pinned: `org.ow2.asm:asm`, `asm-tree` 9.10.1,
   `org.jacoco:org.jacoco.core` 0.8.15, JUnit 5, ArchUnit 1.4.1. Gates bound to `verify`:
   Checkstyle (`checkstyle.xml`), PMD (`pmd-ruleset.xml`, `pmd-ruleset-tests.xml`), SpotBugs
   (`spotbugs-exclude.xml`), JaCoCo `prepare-agent` + `check` with the floor 90% line / 85% branch
   per module. Profile `pitest` as `agents/MUTATION.md` describes it. The rule files follow
   `agents/CODE_STYLE.md`.
2. **`.github/workflows/ci.yml`.** On push and pull request: JDK 21 (Temurin), `mvn -B verify`,
   `python3 scripts/check-wiki-docs.py`, then
   `java -jar fast-crap-cli/target/fast-crap-cli-*-all.jar --help` (proves the shaded jar starts).
3. **`ModuleRulesTest`** in `fast-crap-cli/src/test/java/tech/konnek/fastcrap/`, one ArchUnit rule
   per mechanised rule of `agents/MODULES.md`, failing from the first commit.
4. **Module `scoring`**: every public type and every `scoring.internal` class of Phase 3, with
   `CoverageKind.INSTRUCTION` only (the other constants arrive in slice 8) and `ClassFilter` always
   empty (slice 7 gives it meaning). `ScoringRequest` accepts one class location and one exec file
   here; slice 6 lifts that.
5. **Module `reports`**: `Reports`, `ReportFiles`, `ReportsFactory`, `FileReports`,
   `ConsoleSummary`; the `ReportFile` port without adapters yet, so `write` with an empty
   `ReportFiles` writes nothing.
6. **Module `cli`**: `FastCrapCommand`, `cli.internal.Arguments`, `UsageException`, `CommandRun`.
   Flags: `--classes`, `--exec`, `--threshold`, `--help`; exit codes 0 / 1 / 2.
7. **Packaging.** `maven-shade-plugin` attaches `fast-crap-cli-<version>-all.jar` with
   `Main-Class: tech.konnek.fastcrap.modules.cli.FastCrapCommand`, ASM and JaCoCo relocated under
   `tech.konnek.fastcrap.shaded`. The plain jar stays the main artifact.

Complexity, as `Complexity.of` counts it: `1 + conditional jumps + sum over switches of (distinct
targets including default - 1)`, minus every instruction `JavacPatterns.generatedDecisions`
returns. Exception handlers add nothing. Each pattern has a golden source in
`src/test/resources/patterns/`:

| Pattern | Recognised by | Not counted |
|---|---|---|
| string switch | `String.hashCode()` followed by a switch | that switch and the `String.equals` jumps of its cases; the second switch on the case index counts |
| try-with-resources | `IFNULL`/`IFNONNULL` on a local whose guarded path calls `close()` on it; jumps in a handler that calls `Throwable.addSuppressed` | those jumps |
| assert | `GETSTATIC <owner>.$assertionsDisabled` then `IFNE` | that jump; the asserted condition counts |

Known difference, written into the README: a boolean expression stored or returned as a value
(`return a == b;`) compiles to a jump and counts 1, as in JaCoCo.

Version check, `ClassVersion.requireSupported`: reads bytes 6-7 of the class file; below 65 ->
the "compiled for Java N" message (N = version - 44); ASM rejecting the file as too new -> the
"newer than this fast-crap release reads" message.

The README gets: what CRAP is, the install-free `java -jar` command, the flags so far, exit codes,
the complexity definition and the known difference.

## The tests that prove it

Test fixtures: a test helper `FixtureBuild` compiles Java sources from
`src/test/resources/fixtures/` and `patterns/` with `javax.tools.JavaCompiler` (`--release 21`)
into a temp directory, instruments them with JaCoCo's `Instrumenter`, runs named methods through
JaCoCo's `LoggerRuntime`, and writes the `jacoco.exec`. No checked-in binaries.

- `CrapTest` -- rows `(complexity, coverage) -> score`: `(1, 1.0) -> 1.0`, `(1, 0.0) -> 2.0`,
  `(12, 0.0) -> 156.0`, `(5, 0.5) -> 8.125`; and rows for `Crap.load`, including 0 at or below the
  threshold.
- `ComplexityCountTest` -- one row per construct, through `CrapScoring.score`: straight line 1, `if`
  2, `if`/`else if` 3, `&&` 3, `||` 3, `?:` 2, `for` 2, `while` 2, `do`/`while` 2, classic switch
  with 3 cases + `default` 4, pattern switch with 3 cases 4, `when` guard +1, `instanceof` pattern
  2, string switch with 3 cases 4, enum switch with 2 cases 3, try-with-resources (one and two
  resources) 1, `assert x > 0` 2, a lambda with an `if` -> its own row with 2 and the enclosing
  method 1.
- `AgreesWithJacocoTest` -- for every fixture method without a javac pattern, the complexity equals
  JaCoCo's complexity counter for that method.
- `CoverageTest` -- a method run fully 1.0, a method whose one branch ran a ratio strictly between 0
  and 1 equal to JaCoCo's instruction ratio, a class never loaded 0.0.
- `MethodSetTest` -- bridge method not scored, abstract method not scored, class annotated with a
  class-retention `@Generated` not scored, lambda scored as `com.example.Order#lambda$price$0(Item)`.
- `InvalidInputTest` -- one row per Phase 1 message of this slice: class path missing, exec file
  missing, a text file as exec, a recompiled class (stale), a class compiled with `--release 17`,
  a class whose version bytes are patched to 99, an empty class directory.
- `ConsoleSummaryTest` -- the console lines of the Phase 1 mock-up, exactly, for exit 1 and exit 0.
- `CommandRunTest` -- exit 0, 1, 2; `--threshold` missing message; unknown flag prints usage and
  exits 2; `--help` prints usage and exits 0.
- `ModuleRulesTest` -- green.

## How a human sees it working

```text
mvn -B verify
java -jar fast-crap-cli/target/fast-crap-cli-1.0.0-SNAPSHOT-all.jar \
  --classes fast-crap-cli/target/classes --exec fast-crap-cli/target/jacoco.exec --threshold 6
echo $?
```

The console shows fast-crap's own methods scored, the summary line, every method above 6 worst
first, and `OK` or `FAILED`; `echo $?` prints 0 or 1. Running it again with `--threshold 0`
prints the threshold message and exit code 2. The developer now knows which of their methods are
complex and untested.

## Depends on

Nothing. Every later slice reuses its `scoring` and `reports` modules and its build.
