# fast-crap -- the CRAP metric for Java 21 and newer

Phases filled in this plan: 1 Product requirements, 2 System architecture, 3 Program design,
4 Vertical slices.

## 1. Product requirements

### The problem

- CRAP scores a method by how complex it is and how little the tests run it:
  `CRAP = complexity^2 * (1 - coverage)^3 + complexity`. A method above a chosen threshold is
  risky to change.
- crap4j, the original tool (2008), cannot read the class files that Java 21 and newer compilers
  write, and it ships its own JUnit 3/4 runner, so it cannot run JUnit 5 either.
- Today's workaround: JaCoCo writes an XML report, and a third-party Maven plugin applies the
  formula to it -- an extra step, JaCoCo's idea of complexity, one output (an HTML page).
- fast-crap reads the compiled classes, counts complexity itself, and takes coverage straight
  from the `jacoco.exec` files the tests leave behind.

### Who has it

- Java 21+ developers who measure coverage with JaCoCo and want the complex, badly tested methods.
- CI pipelines that stop a change adding such a method.
- The maintainers of fast-crap itself, who hold their own code to the same bar (slice 11).

### What the user does, step by step

From the command line (slices 1, 3-8):

1. Runs the tests with the JaCoCo agent, as today. This leaves `target/jacoco.exec`.
2. Runs
   `java -jar fast-crap-cli-<version>-all.jar --classes target/classes --exec target/jacoco.exec --threshold 30`.
3. Reads the console summary (mock-up below): methods scored, how many above the threshold,
   highest score, CRAP load, then each method above the threshold, worst first.
4. Opens the HTML report, by default `target/reports/fast-crap/index.html` (slice 3), and sorts it.
5. Reads the exit code: `0` no method above the threshold, `1` at least one above, `2` the input
   was wrong (message on the error stream, nothing scored).

From Maven (slices 2, 9):

1. Adds the plugin to the `pom.xml` with a threshold:
   `<plugin><groupId>tech.konnek.fast-crap</groupId><artifactId>fast-crap-maven-plugin</artifactId>`
   `<configuration><threshold>30</threshold></configuration></plugin>`.
2. Runs `mvn verify fast-crap:check` (or binds `check` to `verify` in an execution).
3. Sees the same console summary in the build log, then `BUILD FAILURE` when a method is above the
   threshold, `BUILD SUCCESS` otherwise. The HTML report is in `target/reports/fast-crap/`.
4. Uses `fast-crap:report` instead when the scores should be written but never fail the build, and
   lists that goal under `<reporting>` to get a "fast-crap" page on the Maven site (slice 9).

What counts:

- **Threshold.** Required; there is no default. A method fails when its score is strictly above it
  (a score equal to the threshold passes).
- **Complexity.** The cyclomatic complexity of the method as it reads in source: 1, plus one per
  `if`, loop condition, `&&`, `||`, `?:`, `case` label (not `default`), pattern-match test and
  `when` guard; `catch` adds nothing. Branches the compiler adds without the developer writing them (string switches,
  try-with-resources, `assert` checks) are not counted.
- **Coverage.** By default the share of the method's bytecode instructions the tests ran (0 to 1).
  Slice 8 adds line and branch coverage.
- **Which methods.** Every method with code, including each lambda as its own row
  (`com.example.Order#lambda$price$0(Item)`). Not scored: abstract and native methods, bridge and
  other compiler-made methods, and classes or methods marked with an annotation named
  `...Generated` that is kept in the class file.
- **CRAP load** (crap4j's figure, the estimated work to bring the code under the threshold): per
  method above the threshold `complexity * (1 - coverage) + complexity / threshold`, summed.
- **% above threshold:** methods above the threshold / methods scored * 100.

Unhappy paths (CLI: message on the error stream and exit code 2; Maven: build error with the same
text):

| Situation | Message |
|---|---|
| `--threshold` missing | `fast-crap: --threshold is required, e.g. --threshold 30 (crap4j's classic value)` |
| threshold not a number > 0 | `fast-crap: --threshold must be a number above 0, got 'abc'` |
| `--classes` or `--exec` missing, or an unknown flag | the usage text (as for `--help`, which exits 0) |
| a class path does not exist | `fast-crap: no class files at build/clases` |
| the coverage file does not exist (CLI) | `fast-crap: no coverage file at target/jacoco.exec` |
| the coverage file is not one this release reads | `fast-crap: target/jacoco.exec is not a JaCoCo coverage file this release reads (<reason>)` |
| a class was recompiled after the tests ran | `fast-crap: target/jacoco.exec was recorded against a different build of com.example.Order (and 4 more classes); run the tests again, then fast-crap` |
| a class compiled for Java below 21 | `fast-crap: com/example/Old.class is compiled for Java 17 (class version 61); fast-crap scores Java 21 and newer` |
| a class newer than this release reads | `fast-crap: com/example/New.class has class version 71, newer than this fast-crap release reads; update fast-crap` |
| nothing to score (empty, or everything excluded) | `fast-crap: no methods to score in target/classes` |
| line coverage on classes without line numbers (slice 8) | `fast-crap: com/example/Order.class was compiled without line numbers; use --coverage instruction or compile with -g` |

Maven only: a module with classes but no `jacoco.exec` scores every method as uncovered (coverage
0) by default; with `<missingCoverage>skip</missingCoverage>` it logs
`[WARNING] fast-crap: no coverage file at target/jacoco.exec; module skipped` and continues.
A module with `pom` packaging is skipped silently; one without compiled classes logs
`[INFO] fast-crap: no classes in target/classes; module skipped`.

### What is different afterwards

- A Java 21+ project gets CRAP scores from its class files and `jacoco.exec` files: no XML
  report step, no crap4j, no formula plugin.
- One run writes the console summary, an HTML page, a JSON file for dashboards and a crap4j-style
  XML file for tools that already read crap4j results.
- Lambdas are scored on their own; a complex lambda cannot hide in a simple method.

### Out of scope

- Switching an existing project to fast-crap; each project plans that itself.
- A Gradle plugin; Gradle users run the CLI jar.
- Collecting coverage: no test runs, no coverage agent.
- Source-retention `@Generated` annotations: not in the class file; exclude by pattern (slice 7).
- Kotlin, Scala or Groovy compiler patterns; only `javac` patterns are filtered.
- History, trends, or scoring only the lines a change touched.

### Mock-up

Console, exit code 1:

```text
fast-crap 1.0.0 -- coverage: instruction, threshold: 30.0
Scored 412 methods: 3 above the threshold (0.7%), highest 156.0, CRAP load 21.4

   CRAP   CC  COVERAGE  METHOD
  156.0   12      0.0%  com.example.Order#price(Cart, int)
   42.3    8     21.4%  com.example.Order#lambda$price$0(Item)
   31.0    5     10.0%  com.example.Invoice#total()

HTML report: target/reports/fast-crap/index.html
FAILED: 3 methods above the threshold 30.0
```

Exit code 0 ends with `OK: no method above the threshold 30.0` and lists no methods.

The HTML page is mocked up in [slice 3](fast-crap/3-browse-scores-in-html.md).

## 2. System architecture

### Flow

Command line:

```mermaid
sequenceDiagram
    actor Dev as Developer / CI
    participant CLI as fast-crap CLI
    participant FS as File system
    Dev->>CLI: java -jar ... --classes --exec --threshold
    CLI->>FS: read every .class under --classes (dirs, jars)
    CLI->>CLI: check class version (65 .. newest ASM reads), else exit 2
    CLI->>CLI: count complexity per method (own ASM code)
    CLI->>FS: read --exec files (JaCoCo format), merge
    CLI->>CLI: JaCoCo analysis: covered instructions/lines/branches per method
    CLI->>CLI: stale class ids? exit 2
    CLI->>CLI: join by class+method+descriptor, score, summarise
    CLI->>FS: write HTML / JSON / XML reports
    CLI-->>Dev: console summary, exit 0 / 1 / 2
```

Maven:

```mermaid
sequenceDiagram
    actor Dev as Developer / CI
    participant MVN as Maven
    participant P as fast-crap-maven-plugin
    participant Core as fast-crap-cli (scoring, reports)
    Dev->>MVN: mvn verify fast-crap:check
    MVN->>MVN: tests with JaCoCo agent -> target/jacoco.exec
    MVN->>P: check (threshold, classes, exec files, ...)
    P->>P: pom packaging? skip. exec missing? uncovered or skip
    P->>Core: CrapScoring.score(request)
    Core-->>P: result (scores, summary) or input error
    P->>Core: write reports, console summary to the Maven log
    P-->>MVN: ok / MojoFailureException (above threshold) / MojoExecutionException (input)
```

`fast-crap:report` follows the Maven diagram without the failure step; inside `mvn site` Maven
calls it as a site report and it writes its page into the site (slice 9).

### Contracts

The command line (complete after slice 8):

| Flag | Repeatable | Meaning | Slice |
|---|---|---|---|
| `--classes <dir or jar>` | yes (slice 6) | compiled classes to score | 1 |
| `--exec <file>` | yes, merged (slice 6) | JaCoCo coverage file | 1 |
| `--threshold <number>` | no | required, > 0 | 1 |
| `--html <file>` | no | HTML report path, default `target/reports/fast-crap/index.html` | 3 |
| `--json <file>` | no | write the JSON report there | 4 |
| `--xml <file>` | no | write the crap4j XML report there | 5 |
| `--include <glob>` / `--exclude <glob>` | yes | class name patterns, see slice 7 | 7 |
| `--coverage instruction\|line\|branch` | no | default `instruction` | 8 |
| `--help` | no | usage text, exit 0 | 1 |

Exit codes: `0` nothing above the threshold, `1` at least one method above, `2` input error.

Maven parameters (goals `check` and `report`) are written out in
[slice 2](fast-crap/2-fail-the-maven-build.md); each later slice adds its own.

The JSON shape is written out in [slice 4](fast-crap/4-scores-as-json.md), the XML shape in
[slice 5](fast-crap/5-crap4j-xml-for-existing-tools.md).

### Data

- No database. Read: `.class` files (directories walked recursively; jars read entry by entry,
  `META-INF/**`, `module-info.class` and `package-info.class` skipped) and JaCoCo `.exec` files.
- Written: only the report files named above; parent directories are created; an existing file is
  replaced.

### External systems

- **JaCoCo coverage files.** Read with `org.jacoco.core` 0.8.15. A file from a JaCoCo release with
  an incompatible format, or not a coverage file at all, ends in exit 2 with JaCoCo's reason.
  Coverage files are matched to classes by JaCoCo's class id (a checksum of the class bytes): a
  class absent from every coverage file was never loaded and has coverage 0; a class present under
  another id is stale and ends the run with exit 2.
- **ASM.** `org.ow2.asm` 9.10.1, the version JaCoCo 0.8.15 is built against, so both read the same
  class versions. Updating either means updating both.
- **Maven.** Plugin API 3.9.x, Java 21 runtime. Reporting via `maven-reporting-impl` 4.0.0.
- **Maven Central** (slice 10): a failed upload fails the release workflow; the tag stays and the
  workflow is re-run by hand.

## 3. Program design

Layout and visibility follow `agents/MODULES.md`: base package `tech.konnek.fastcrap`, every module
under `tech.konnek.fastcrap.modules`, a framework-free public package, everything else in
`internal`. With no container, each module publishes a factory.

### Signatures

```java
// module scoring -- artifact fast-crap-cli
package tech.konnek.fastcrap.modules.scoring;
public interface CrapScoring {                          // the only public type doing I/O
    ScoringResult score(ScoringRequest request) throws InvalidInput;
}
public record ScoringRequest(List<Path> classLocations, List<Path> execFiles, double threshold,
                             CoverageKind coverage, ClassFilter filter) {}  // ctor: threshold > 0, lists non-empty
public record ClassFilter(List<String> includes, List<String> excludes) {} // slice 7; empty = all
public enum CoverageKind { INSTRUCTION, LINE, BRANCH }                      // LINE, BRANCH: slice 8
public record MethodId(String className, String methodName, String descriptor, String displayName) {}
public record MethodScore(MethodId id, int complexity, double coverage, double crap,
                          double crapLoad, boolean aboveThreshold) {}       // ctor: 0 <= coverage <= 1
public record Summary(int methods, int aboveThreshold, double highest, double crapLoad,
                      double percentAboveThreshold, double threshold, CoverageKind coverage) {}
public record ScoringResult(List<MethodScore> scores, Summary summary) {}  // worst first
public final class InvalidInput extends Exception { public InvalidInput(String userMessage); }
public final class ScoringFactory { public static CrapScoring scoring(); }

// module reports -- artifact fast-crap-cli; names scoring, never the other way
package tech.konnek.fastcrap.modules.reports;
public interface Reports {
    List<String> consoleLines(ScoringResult result);                     // no I/O
    void write(ScoringResult result, ReportFiles files) throws IOException;
}
public record ReportFiles(Optional<Path> html, Optional<Path> json, Optional<Path> xml) {}
public final class ReportsFactory { public static Reports reports(); }

// module cli -- artifact fast-crap-cli; names scoring and reports
package tech.konnek.fastcrap.modules.cli;
public final class FastCrapCommand { public static void main(String[] args); }

// module maven -- artifact fast-crap-maven-plugin; mojos in internal (they carry @Mojo)
package tech.konnek.fastcrap.modules.maven.internal;
public class CheckMojo extends AbstractMojo { }                          // slice 2
public class ReportMojo extends AbstractMavenReport { }                  // slice 9
```

`scoring.internal` (no adapter packages: ASM and JaCoCo each have one implementation, so per
MODULES.md they sit in `internal`, with no port):

```java
final class BytecodeCrapScoring implements CrapScoring { BytecodeCrapScoring(); }
record ClassFile(String location, String name, byte[] bytes) {}
final class ClassFiles   { static List<ClassFile> read(List<Path> locations, ClassFilter filter) throws InvalidInput; }
final class ClassVersion { static void requireSupported(ClassFile file) throws InvalidInput; }
final class Complexity   { static Map<String, Integer> of(ClassFile file); }   // key: name + descriptor
final class JavacPatterns { static Set<AbstractInsnNode> generatedDecisions(MethodNode method); }
final class ExecCoverage {
    static ExecCoverage load(List<Path> execFiles) throws InvalidInput;
    List<IClassCoverage> analyze(List<ClassFile> classes) throws InvalidInput;  // stale -> InvalidInput
}
final class Coverage { static double ratio(IMethodCoverage method, CoverageKind kind) throws InvalidInput; }
final class Crap     { static double score(int complexity, double coverage);
                       static double load(int complexity, double coverage, double threshold); }
final class Names    { static String displayName(String className, String methodName, String descriptor); }
```

`reports.internal`: `FileReports implements Reports` and `ConsoleSummary`; the port
`ReportFile { void write(ScoringResult result, Path file) throws IOException; }` has three
production implementations, one adapter package each: `internal.html` (slice 3), `internal.json`
(slice 4), `internal.xml` (slice 5). `ReportsFactory` builds `FileReports` with all three, since
`internal` never names an adapter. `cli.internal`: `Arguments`, `UsageException`, `CommandRun`.

### Call stack

```diff
+ FastCrapCommand.main(args) -> System.exit(CommandRun.run(args, System.out, System.err))
+   Arguments.parse(args) -> Arguments(request, files)   // UsageException -> usage, exit 2
+   CrapScoring.score(request) -> ScoringResult          // InvalidInput -> message, exit 2
+     ClassFiles.read(locations, filter)
+       ClassVersion.requireSupported(file)
+     ExecCoverage.load(execFiles).analyze(classes)
+     Complexity.of(file)
+       JavacPatterns.generatedDecisions(method)
+     Coverage.ratio(methodCoverage, kind); Crap.score(..); Crap.load(..)
+   Reports.consoleLines(result) -> out
+   Reports.write(result, files)
+   -> 1 if summary.aboveThreshold() > 0 else 0
```

`ExecCoverage.analyze` feeds each class's bytes to one JaCoCo `Analyzer` over a
`CoverageBuilder`; a non-empty `getNoMatchClasses()` is the stale-build error. Scored are the
methods JaCoCo reports with at least one instruction, which drops bridge and compiler-made methods
and kept `...Generated` annotations; their complexity comes from `Complexity.of`. The Maven call
stack is in slice 2.

### File tree

```diff
+ pom.xml  checkstyle.xml  pmd-ruleset.xml  pmd-ruleset-tests.xml  spotbugs-exclude.xml  README.md
+ .github/workflows/ci.yml  .github/workflows/release.yml (slice 10)
+ fast-crap-cli/pom.xml                             plain jar + shaded "-all" jar
+ fast-crap-cli/src/main/java/tech/konnek/fastcrap/modules/
+   scoring/  (public types above)  internal/
+   reports/  Reports.java  ReportFiles.java  ReportsFactory.java  internal/{html,json,xml}/
+   cli/      FastCrapCommand.java  internal/
+ fast-crap-cli/src/test/java/tech/konnek/fastcrap/ModuleRulesTest.java
+ fast-crap-cli/src/test/resources/patterns/  fixtures/
+ fast-crap-maven-plugin/pom.xml
+ fast-crap-maven-plugin/src/main/java/tech/konnek/fastcrap/modules/maven/internal/
+ fast-crap-maven-plugin/src/test/java/tech/konnek/fastcrap/ModuleRulesTest.java
+ fast-crap-maven-plugin/src/it/                    maven-invoker-plugin projects
```

### Seams

- `CrapScoring` and `Reports` are the only ways in; the CLI and the plugin never name ASM, JaCoCo
  or an `internal` type, and get their implementations from the factories.
- `ReportFile` is the one port (three implementations); a new format is a new adapter package.
- `ModuleRulesTest` (ArchUnit 1.4.1) enforces every mechanised rule of `agents/MODULES.md` from the
  first commit; with no legacy code there is no violations report.

### Alternatives considered

- **JaCoCo's complexity counter:** less code, but complexity would follow JaCoCo's filters; the
  maintainer chose an own source-like count.
- **Reading JaCoCo's XML report** (today's workaround): an extra report step per module.
- **Own probe replay:** breaks whenever JaCoCo changes strategy; its `Analyzer` is exact.
- **picocli, Jackson:** a dependency each for ten flags and one fixed shape; hand-written parsing
  and a small escaping writer suffice; XML uses the JDK's `XMLStreamWriter`.
- **Only a shaded jar:** the plugin would carry relocated copies.
- **The older boundary layout** (`domain`/`db`/`http` packages): a new codebase starts on the
  target layout of `agents/MODULES.md`.

## 4. Vertical slices

1. [Score a project's methods from the command line](fast-crap/1-score-from-the-command-line.md)
2. [Fail the Maven build when a method is above the threshold](fast-crap/2-fail-the-maven-build.md)
3. [Browse every score in an HTML page](fast-crap/3-browse-scores-in-html.md)
4. [Feed the scores to a dashboard as JSON](fast-crap/4-scores-as-json.md)
5. [Feed the scores to tools that read crap4j results](fast-crap/5-crap4j-xml-for-existing-tools.md)
6. [Score a build whose tests run in several lanes or modules in one run](fast-crap/6-score-several-lanes-in-one-run.md)
7. [Leave packages or classes out of the score](fast-crap/7-leave-code-out.md)
8. [Score by line or branch coverage instead](fast-crap/8-line-or-branch-coverage.md)
9. [See the scores on every build without failing it, also on the Maven site](fast-crap/9-report-without-failing.md)
10. [Add fast-crap to a project from Maven Central](fast-crap/10-use-from-maven-central.md)
11. [Keep fast-crap's own code under the threshold](fast-crap/11-score-fast-crap-itself.md)
