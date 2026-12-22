# fast-crap for Java

fast-crap scores every method of your Java code from the compiled class files and the `jacoco.exec` files your tests
already leave behind, on the command line and in a Maven build. The download is in [Installation](../README.md#installation).

## Using the command line

Download `fast-crap-cli-<version>-all.jar` (it bundles everything it needs) and run it with
Java 21 or newer.

| Flag | Repeatable | Meaning |
|---|---|---|
| `--classes <dir or jar>` | yes | compiled classes to score |
| `--exec <file>` | yes, merged | a JaCoCo coverage file |

The flags both kinds of run take (`--threshold`, `--html`, `--json`, `--xml`, `--include`, `--exclude`, `--coverage`,
`--help`), the exit codes and the refusals are in [Using the command line](../README.md#using-the-command-line).

Several `--exec` files are merged: a method counts as covered where any of them ran it, so unit
tests and integration-test lanes can be scored together.

### Class patterns

Class patterns (`--include`, `--exclude`) match the fully qualified class name with dots: `*` is
any run of characters except `.`, `**` any run including `.`, `?` one character except `.`.
`com.example.Order*` covers `Order` and its nested classes (`com.example.Order$Line`). A class is
scored when no include is given or one matches, and no exclude matches.

## Using the Maven plugin

Add the plugin with a threshold, run the tests with the JaCoCo agent, then check:

```xml
<plugin>
  <groupId>tech.konnek.fast-crap</groupId>
  <artifactId>fast-crap-maven-plugin</artifactId>
  <version>2.1.1</version>
  <configuration>
    <threshold>30</threshold>
  </configuration>
</plugin>
```

```text
mvn verify fast-crap:check
```

The build log ends with the console summary and, when a method is above the threshold,
`BUILD FAILURE` with `FAILED: 3 methods above the threshold 30.0`. Paths in the messages are
relative to the project's base directory.

Goals:

| Goal | What it does |
|---|---|
| `check` | writes the reports, then fails the build when a method is above the threshold |
| `report` | writes the reports and never fails the build |
| `report` under `<reporting>` | adds a "fast-crap" page to the Maven site (`mvn verify site`) |

Parameters (user properties in brackets):

| Parameter | Default |
|---|---|
| `threshold` (`fastcrap.threshold`) | none, required, above 0 |
| `classesDirectories` | `${project.build.outputDirectory}` |
| `execFiles` | `${project.build.directory}/jacoco.exec` |
| `coverageReports` | none; Clover XML, Cobertura XML or Istanbul `coverage-final.json` files to score instead of `classesDirectories` and `execFiles` (see [PHP](php.md#using-the-maven-plugin), [JavaScript](javascript.md#using-the-maven-plugin) and [TypeScript](typescript.md#using-the-maven-plugin)) |
| `sources` | none; where the sources are when a report names paths that do not exist here; only with `coverageReports` |
| `missingCoverage` (`fastcrap.missingCoverage`) | `uncovered`: no coverage file means every method counts as untested; `skip`: warn and skip the module (case ignored) |
| `htmlReport` | `${project.build.directory}/reports/fast-crap/index.html` |
| `jsonReport`, `xmlReport` | not written unless set |
| `includes`, `excludes` | all classes / none; classes or files: with `coverageReports` a glob matches the file path relative to the module's base directory |
| `coverage` (`fastcrap.coverage`) | `instruction`; or `line`, `branch` (case ignored) |

A module with `pom` packaging is skipped silently; a module whose class directories hold no
`.class` file logs `fast-crap: no classes in target/classes; module skipped`. A default class
directory that does not exist is skipped the same way; a configured one that does not exist fails
the build with `fast-crap: no class files at <path>`. When several `execFiles` are listed and only
some exist, the build fails with `fast-crap: no coverage file at <path>` for the absent one.

### Report only

A team that is not ready to gate on CRAP yet can see the scores of every build without failing it:

```text
mvn verify fast-crap:report
```

The build log shows the same summary as `check`, ending with
`REPORT ONLY: 3 methods above the threshold 30.0; the build is not failed`, then `BUILD SUCCESS`.
The HTML page is written to `target/reports/fast-crap/index.html`, as `check` writes it.

- `report` takes the parameters of `check` listed above, except `htmlReport`: the page always goes
  to the report output directory (`${project.build.directory}/reports`) under `fast-crap/index.html`.
  The `threshold` stays required: it decides which rows are red and what the summary counts.
- Input errors end the build with their message, as they do for `check`; only a method above the
  threshold does not.
- A module with `pom` packaging or without `.class` files is skipped; Maven logs
  `Skipping tech.konnek.fast-crap:fast-crap-maven-plugin:<version>:report report goal`.
- A project that binds `check` to `verify` still fails there, before `report` runs, when a method is
  above the threshold; leave `check` unbound while the team only watches its scores.

### Maven site

A team that publishes a Maven site can show the scores beside its other project reports. List the
`report` goal under `<reporting>` and pin `maven-site-plugin` 3.20.0 or newer, the first release
that runs Doxia 2 (the line `maven-reporting-impl` 4 belongs to):

```xml
<build>
  <plugins>
    <plugin>
      <groupId>org.apache.maven.plugins</groupId>
      <artifactId>maven-site-plugin</artifactId>
      <version>3.20.0</version>
    </plugin>
  </plugins>
</build>

<reporting>
  <plugins>
    <plugin>
      <groupId>tech.konnek.fast-crap</groupId>
      <artifactId>fast-crap-maven-plugin</artifactId>
      <version>2.1.1</version>
      <configuration>
        <threshold>30</threshold>
      </configuration>
      <reportSets>
        <reportSet>
          <reports>
            <report>report</report>
          </reports>
        </reportSet>
      </reportSets>
    </plugin>
  </plugins>
</reporting>
```

```text
mvn verify site
```

`site` compiles nothing and runs no tests, so `verify` goes first: it leaves the classes and
`target/jacoco.exec` that the report reads. The page lands in `target/site/fast-crap/index.html`,
and "fast-crap" appears under Project Reports (`target/site/project-reports.html`). The build log
shows the same summary as `report`; the build is not failed by a method above the threshold.
`<configuration>` under `<reporting>` takes the parameters of `report` listed above.

## Complexity

fast-crap counts the cyclomatic complexity of each method the way it reads in source:

```text
complexity = 1 + one per decision
```

| Counts 1 each | Counts nothing |
|---|---|
| `if`, `else if` | `else` |
| loop condition (`for`, `while`, `do`/`while`, enhanced `for`) | `try`, `finally`, `catch` |
| `&&`, `\|\|` (each operand jump) | `default` of a switch |
| `?:` | branches only the compiler wrote (below) |
| each switch target (`case 1, 2 ->` is one target) | |
| `instanceof` pattern test, record pattern test | |
| `when` guard | |

It is counted from the bytecode -- javac compiles each source decision into a conditional jump or
a switch target -- so the rule in bytecode terms is `1 + conditional jumps + sum over switches of
(distinct targets including default - 1)`. Then the jumps javac adds without you writing them are
removed again:

| What you wrote | What javac adds | fast-crap |
|---|---|---|
| `switch` on a `String` | a switch on `hashCode()` plus `equals` checks, then a second switch | counts only the second switch: one per case |
| try-with-resources | null checks on the resource, jumps in the suppressed-exception handler | not counted |
| `assert x > 0` | a check of `$assertionsDisabled`, and a jump in `<clinit>` that sets it | not counted; `x > 0` counts |
| record pattern `case Point(int x, int y)` | handlers around the accessor calls that rethrow `MatchException` | not counted; the pattern test counts |
| exhaustive `switch` without `default` | a default that throws | adds nothing by the switch rule |

One known difference from source-level tools: a boolean expression stored or returned as a value
(`return a == b;`) compiles to a jump and counts 1, as it does in JaCoCo.

## Coverage

Coverage comes from your `jacoco.exec` files, read with JaCoCo's own analyzer, so it matches
JaCoCo's numbers exactly.

| `--coverage` | Ratio | A method without any |
|---|---|---|
| `instruction` (default) | covered bytecode instructions / instructions | -- |
| `line` | covered lines / lines (a partly covered line counts) | classes without line numbers are an error |
| `branch` | covered branches / branches | no branches: 1.0 if the method ran at all, else 0.0 |

A class that appears in no coverage file was never loaded by the tests: its methods have
coverage 0.

## Which methods are scored

- Every method with code: constructors and static initialisers included, and each **lambda as its
  own row** (`com.example.Order#lambda$price$0(Item)`), so a complex lambda cannot hide inside a
  simple method.
- Not scored: abstract and native methods, bridge and other synthetic methods (lambdas excepted),
  synthetic classes, and classes or methods annotated with an annotation kept in the class file
  whose name contains `Generated` (Lombok, MapStruct, and similar). Generators whose annotation
  the compiler drops need an `--exclude`.
- Compiler-made methods JaCoCo does not measure (enum `values`/`valueOf`, a record's
  `equals`/`hashCode`/`toString`, empty private constructors) are scored with coverage 1 when the
  tests loaded their class, else 0.

## How it works inside

![How fast-crap scores a build: read classes, read coverage, measure, score, report](images/how-it-works.svg)

1. **Read the classes.** Directories are walked and jars read entry by entry (`META-INF/**`,
   `module-info`, `package-info` skipped). Each class is parsed with ASM 9.10.1. Class files below
   Java 21 (version 65) are refused, and so are versions newer than the bundled ASM reads.
2. **Read the coverage.** All `jacoco.exec` files are merged by JaCoCo 0.8.15. JaCoCo identifies
   a class by a checksum of its bytes, which is how fast-crap notices stale coverage: if a class
   was recompiled after the tests ran, or two coverage files come from different builds, it stops
   with a message instead of reporting numbers that belong to other code.
3. **Measure each method.** JaCoCo's analyzer maps the recorded probes to covered instructions,
   lines and branches per method -- fast-crap does not reimplement JaCoCo's probe placement. The
   complexity is fast-crap's own count, so the definition above holds independently of JaCoCo's
   filters.
4. **Score and report.** Each method gets its CRAP score; the result is sorted worst first and
   handed to the report writers.

Why ASM and JaCoCo stay in step: JaCoCo 0.8.15 is built against ASM 9.10.1, so both read exactly
the same class versions; upgrading one means upgrading the other.

Code layout (details in [`agents/MODULES.md`](../agents/MODULES.md)):

| Module | Artifact | Role |
|---|---|---|
| `scoring` | `fast-crap-cli` | reads classes and coverage, counts complexity, scores |
| `reports` | `fast-crap-cli` | console lines and the HTML / JSON / XML files |
| `cli` | `fast-crap-cli` | the `java -jar` entry point |
| `maven` | `fast-crap-maven-plugin` | the `check` and `report` goals |
