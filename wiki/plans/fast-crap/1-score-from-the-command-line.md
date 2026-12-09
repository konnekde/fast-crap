# Slice 1 -- Score a project's methods from the command line

Part of [fast-crap](../fast-crap.md).

A Java 21+ developer runs one command on their compiled classes and their `jacoco.exec` and sees
which methods are above the threshold, worst first, with an exit code a script can act on. This is
the whole tool at its smallest: class directories, coverage files, instruction coverage, the
console summary only.

## The change

Build order inside this slice:

1. **Repository and build.** Parent `pom.xml` (`tech.konnek.fast-crap:fast-crap-parent`, Java
   release 21, UTF-8) with the module `fast-crap-cli`. Pinned: `org.ow2.asm:asm`, `asm-tree` 9.10.1,
   `org.jacoco:org.jacoco.core` 0.8.15, JUnit 5, ArchUnit 1.4.1. Gates bound to `verify`:
   Checkstyle (`checkstyle.xml`), PMD (`pmd-ruleset.xml`, `pmd-ruleset-tests.xml`), SpotBugs
   (`spotbugs-exclude.xml`), JaCoCo `prepare-agent` + `check` with the floor 90% line / 85% branch
   per module. Profile `pitest` as `agents/MUTATION.md` describes it. The rule files follow
   `agents/CODE_STYLE.md`. `maven-jar-plugin` writes `addDefaultImplementationEntries`.
2. **`.github/workflows/ci.yml`** exists already (see `agents/RELEASE.md`): its `check` job runs
   `mvn -B -ntp verify` on JDK 21 and `java -jar fast-crap-cli/target/fast-crap-cli-*-all.jar
   --help` as soon as `pom.xml` exists, so this slice changes nothing in it. Its `release` job
   skips until slice 11 adds the `release` profile.
3. **`ModuleRulesTest`** in `fast-crap-cli/src/test/java/tech/konnek/fastcrap/`, one ArchUnit rule
   per mechanised rule of `agents/MODULES.md`, failing from the first commit.
4. **Module `scoring`**: the public types of Phase 3 without `ClassFilter` (slice 7 adds it and the
   `filter` component) and with `CoverageKind.INSTRUCTION` only (slice 8 adds the others).
   `scoring.internal`, no port (ASM and JaCoCo have one implementation each):

```java
final class BytecodeCrapScoring implements CrapScoring { BytecodeCrapScoring(); }
record ClassFile(String location, String name, byte[] bytes, ClassNode node) {}
final class ClassFiles   { static List<ClassFile> read(List<Path> locations) throws InvalidInput; }
final class MethodSet    { static List<MethodNode> scored(ClassFile file); }
final class Complexity   { static int of(MethodNode method); }
final class JavacPatterns { static Set<AbstractInsnNode> generatedDecisions(MethodNode method); }
final class ExecCoverage {
    static ExecCoverage load(List<Path> execFiles) throws InvalidInput;
    Analysis analyze(List<ClassFile> classes) throws InvalidInput;      // stale -> InvalidInput
}
record Analysis(Map<String, IClassCoverage> byClass, Set<String> loadedClasses) {}
final class Coverage {
    static double ratio(String className, IMethodCoverage method, CoverageKind kind,
                        boolean classLoaded) throws InvalidInput;
}
final class Crap  { static double score(int complexity, double coverage);
                    static double load(int complexity, double coverage, double threshold); }
final class Names { static String displayName(String className, String methodName, String descriptor); }
```

5. **Module `reports`**: `Reports`, `ReportFiles`, `RunMode` (`GATE` only), `ReportsFactory`;
   `reports.internal.FileReports implements Reports` and `ConsoleSummary`. No report file yet, so
   `write` does nothing until slice 3.
6. **Module `cli`**: `FastCrapCommand.main` reads the version, calls both factories and hands the
   instances to `cli.internal.CommandRun.run(args, out, err, scoring, reports)`;
   `cli.internal.Arguments`, `UsageException`. Flags `--classes`, `--exec` (each may repeat; all
   values are used), `--threshold`, `--help`; exit codes 0 / 1 / 2.
7. **Packaging.** `maven-shade-plugin` attaches `fast-crap-cli-<version>-all.jar` with
   `Main-Class: tech.konnek.fastcrap.modules.cli.FastCrapCommand`, ASM and JaCoCo relocated under
   `tech.konnek.fastcrap.shaded`. The plain jar stays the main artifact.

Reading classes, `ClassFiles.read`: walks directories for `*.class`; checks bytes 6-7 (major
version) and rejects below 65 with the "compiled for Java N" message (N = version - 44); parses
each class with ASM's `ClassReader` into a `ClassNode`, translating ASM's
`IllegalArgumentException` for an unknown version into the "newer than this fast-crap release
reads" message. All of this happens before any coverage file is read.

Which methods, `MethodSet.scored`: every method with code (constructors and `<clinit>` included);
not abstract or native; not `ACC_BRIDGE`; not `ACC_SYNTHETIC` unless its name starts with
`lambda$`; nothing from a class marked `ACC_SYNTHETIC`; nothing from a class, and no method,
carrying a class-file annotation whose simple name contains `Generated`.

Coverage, `Coverage.ratio`: the method's JaCoCo instruction counter. When JaCoCo lists the method
with no instructions, or not at all (its filters drop enum `values`/`valueOf`, record
`equals`/`hashCode`/`toString`, empty private constructors and similar), the ratio is 1.0 if the
class is in `Analysis.loadedClasses` (the coverage files hold data for its class id), else 0.0.

Complexity, `Complexity.of`: `1 + conditional jumps + sum over switches of (distinct targets
including default - 1)`, minus every instruction `JavacPatterns.generatedDecisions` returns.
Exception handlers add nothing. A switch with n case targets therefore adds n whether its default
is written, falls out of the switch, or is javac's synthetic one. Each pattern has a golden source
in `src/test/resources/patterns/`:

| Pattern | Recognised by | Not counted |
|---|---|---|
| string switch | `String.hashCode()` followed by a switch | that switch and the `String.equals` jumps of its cases; the second switch on the case index counts |
| try-with-resources | `IFNULL`/`IFNONNULL` on a local whose guarded path calls `close()` on it; jumps in a handler that calls `Throwable.addSuppressed` | those jumps |
| assert check | `GETSTATIC <owner>.$assertionsDisabled` then `IFNE` | that jump; the asserted condition counts |
| assert setup | in `<clinit>`: `desiredAssertionStatus()` then a jump, ending in `PUTSTATIC $assertionsDisabled` | that jump |
| record pattern | jumps inside the handlers javac wraps around record accessor calls to rethrow as `MatchException` | those jumps; the pattern test itself counts |
| exhaustive switch | default target that only throws `MatchException` or `IncompatibleClassChangeError` | nothing extra to filter: by the switch rule it adds no decision; a test row proves it |

Known difference, written into the README: a boolean expression stored or returned as a value
(`return a == b;`) compiles to a jump and counts 1, as in JaCoCo.

The README gets: what CRAP is, the `java -jar` command, the flags so far, exit codes, the method
set, the complexity definition and the known difference.

## The tests that prove it

Test fixtures: a test helper `FixtureBuild` compiles Java sources from
`src/test/resources/fixtures/` and `patterns/` with `javax.tools.JavaCompiler` (`--release 21`)
into a temp directory, instruments them with JaCoCo's `Instrumenter`, runs named methods through
JaCoCo's `LoggerRuntime`, and writes the `jacoco.exec`. No checked-in binaries.

- `CrapTest` -- rows `(complexity, coverage) -> score`: `(1, 1.0) -> 1.0`, `(1, 0.0) -> 2.0`,
  `(12, 0.0) -> 156.0`, `(8, 0.214) -> 39.1` (rounded), `(6, 0.1) -> 32.2`; rows for `Crap.load`:
  `(12, 0.0, 30) -> 12.4`, `(6, 0.1, 30) -> 5.6`, 0 at or below the threshold.
- `ComplexityCountTest` -- one row per construct, through `CrapScoring.score`: straight line 1, `if`
  2, `if`/`else if` 3, `&&` 3, `||` 3, `?:` 2, `for` 2, `while` 2, `do`/`while` 2, classic switch
  with 3 cases + `default` 4, `case 1, 2 ->` plus `case 3 ->` plus `default` 3, pattern switch with
  3 cases 4, exhaustive enum switch with 3 cases and no `default` 4, `when` guard +1, `instanceof`
  pattern 2, record pattern `case Point(int x, int y)` with one other case 3, string switch with 3
  cases 4, try-with-resources (one and two resources) 1, `assert x > 0` 2 and the class's
  `<clinit>` 1, a lambda with an `if` -> its own row with 2 and the enclosing method 1.
- `AgreesWithJacocoTest` -- for every fixture method without a javac pattern, the complexity equals
  JaCoCo's complexity counter for that method.
- `CoverageTest` -- a method run fully 1.0, a method whose one branch ran a ratio strictly between 0
  and 1 equal to JaCoCo's instruction ratio, a class never loaded 0.0.
- `MethodSetTest` -- bridge method not scored; abstract method not scored; synthetic `$values()` of
  an enum not scored; classes annotated `@Generated` and `@MyGeneratedCode` (class retention) not
  scored; lambda scored as `com.example.Order#lambda$price$0(Item)`; enum `valueOf` and a record's
  `equals` scored with coverage 1.0 when the class was loaded and 0.0 when it was not.
- `InvalidInputTest` -- one row per Phase 1 message of this slice: class path missing, exec file
  missing, a text file as exec, a recompiled class (stale), a class compiled with `--release 17`,
  a class whose major version bytes are patched to 72, an empty class directory.
- `ConsoleSummaryTest` -- the console lines of the Phase 1 mock-up (with the `HTML report` line
  absent until slice 3), exactly, for exit 1 and exit 0; version `dev`, fixed `Clock`.
- `CommandRunTest` -- with in-memory fakes of `CrapScoring` and `Reports`: exit 0, 1, 2;
  `--threshold` missing message; unknown flag prints usage and exits 2; `--help` prints usage and
  exits 0; two `--exec` values both reach the request.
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
