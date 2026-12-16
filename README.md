# fast-crap

fast-crap is an open-source (Apache 2.0) CRAP (Change Risk Anti-Patterns) metric tool for Java 21
and newer. It scores every method of your code by how complex it is and how little your tests run
it -- read straight from the compiled class files and the `jacoco.exec` files your tests already
leave behind. It ships as a command-line jar and a Maven plugin.

- [What is the CRAP metric?](#what-is-the-crap-metric)
- [Why fast-crap](#why-fast-crap)
- [Installation](#installation)
- [Quick start](#quick-start)
- [Using the command line](#using-the-command-line)
- [Using the Maven plugin](#using-the-maven-plugin)
- [Reports](#reports)
- [How the score is calculated](#how-the-score-is-calculated)
- [How it works inside](#how-it-works-inside)
- [Building fast-crap](#building-fast-crap)
- [License](#license)

## What is the CRAP metric?

CRAP scores a method by two things: its cyclomatic complexity `comp` (one plus the number of
decisions) and how much of it your tests run, the coverage `cov` (a ratio from 0 to 1). Complex
*and* untested is the combination that is risky to change.

```text
CRAP(m) = comp(m)^2 * (1 - cov(m))^3 + comp(m)
```

A fully tested method scores its own complexity (`comp`); an untested one scores `comp^2 + comp`.
The classic threshold is 30. Alberto Savoia and Bob Evans (Agitar Software) introduced the metric in
2007; crap4j was the original tool. The full calculation:
[How the score is calculated](#how-the-score-is-calculated).

## Why fast-crap

CRAP points at the methods that are dangerous to change: complex *and* badly tested. A complex
method with good tests is fine; a simple method without tests is fine. The combination is what
bites.

- **crap4j**, the original tool (2007), cannot read the class files Java 21+ compilers write, and
  it brings its own JUnit 3/4 runner, so it cannot run JUnit 5 either.
- **The usual workaround** -- JaCoCo writes an XML report, then another plugin applies the formula
  to it -- costs an extra report step, inherits JaCoCo's idea of complexity, and gives you one
  HTML page.
- **fast-crap** reads the class files itself (ASM), counts complexity itself the way the source
  reads, takes coverage straight from `jacoco.exec` (JaCoCo's own analyzer), and writes console,
  HTML, JSON and crap4j-style XML output.

Side by side (`--`: this README makes no claim):

| | fast-crap | crap4j | JaCoCo XML route |
|---|---|---|---|
| Java 21+ class files | yes (ASM) | no | -- |
| Test runner | none: reads your tests' `jacoco.exec` | own JUnit 3/4 runner | -- |
| Coverage source | `jacoco.exec` directly (JaCoCo's analyzer) | own runner | JaCoCo XML report |
| Extra report step | no | -- | yes |
| Complexity | fast-crap's own count, as the source reads | -- | JaCoCo's definition |
| Output | console, HTML, JSON, crap4j-style XML | `crap_result` XML | one HTML page |
| Maven plugin and CLI | both | -- | -- |
| Status | 1.0.1 on Maven Central | the original tool | -- |

## Installation

fast-crap is published to Maven Central; you do not need to clone or build it.

**Maven plugin.** Add it to the `<build><plugins>` of your `pom.xml`:

```xml
<plugin>
  <groupId>tech.konnek.fast-crap</groupId>
  <artifactId>fast-crap-maven-plugin</artifactId>
  <version>1.0.1</version>
</plugin>
```

`1.0.1` is the latest release on Maven Central; the newest version is listed on
[its Maven Central page](https://central.sonatype.com/artifact/tech.konnek.fast-crap/fast-crap-maven-plugin).
How to configure and run it: [Using the Maven plugin](#using-the-maven-plugin).

**Command-line jar.** Download `fast-crap-cli-<version>-all.jar` from the
[latest GitHub release](../../releases/latest) (every release has the jar attached). It bundles
everything it needs and runs with Java 21 or newer:
[Using the command line](#using-the-command-line). The same jar without the `-all` classifier,
`tech.konnek.fast-crap:fast-crap-cli`, is on Maven Central. The release's `SHA256SUMS` has a line for the jar too:
download it next to the jar and run `sha256sum --check --ignore-missing SHA256SUMS` (macOS:
`shasum -a 256 -c --ignore-missing SHA256SUMS`).

**Native binary, no Java needed.** Every [GitHub release](../../releases/latest) also has the
command-line tool as one file per platform, plus a `SHA256SUMS` file; it takes the same flags as the
jar. Replace `<version>` with the release number:

```text
# Linux (x64, glibc: Debian, Ubuntu, Fedora; the php and node images; not Alpine)
curl -LO https://github.com/konnekde/fast-crap/releases/download/v<version>/fast-crap-<version>-linux-x64
curl -LO https://github.com/konnekde/fast-crap/releases/download/v<version>/SHA256SUMS
sha256sum --check --ignore-missing SHA256SUMS
chmod +x fast-crap-<version>-linux-x64
./fast-crap-<version>-linux-x64 --coverage-report build/clover.xml --threshold 30

# macOS (Apple silicon)
curl -LO https://github.com/konnekde/fast-crap/releases/download/v<version>/fast-crap-<version>-macos-arm64
curl -LO https://github.com/konnekde/fast-crap/releases/download/v<version>/SHA256SUMS
shasum -a 256 -c --ignore-missing SHA256SUMS
chmod +x fast-crap-<version>-macos-arm64
xattr -d com.apple.quarantine fast-crap-<version>-macos-arm64
./fast-crap-<version>-macos-arm64 --coverage-report build/clover.xml --threshold 30
```

```text
# Windows (x64, PowerShell)
Invoke-WebRequest -Uri https://github.com/konnekde/fast-crap/releases/download/v<version>/fast-crap-<version>-windows-x64.exe -OutFile fast-crap-<version>-windows-x64.exe
Invoke-WebRequest -Uri https://github.com/konnekde/fast-crap/releases/download/v<version>/SHA256SUMS -OutFile SHA256SUMS
(Get-FileHash .\fast-crap-<version>-windows-x64.exe -Algorithm SHA256).Hash   # equals the line for this file in SHA256SUMS
.\fast-crap-<version>-windows-x64.exe --coverage-report build\clover.xml --threshold 30
```

- The Linux binary needs glibc; it does not run on Alpine (musl).
- The macOS binary is not signed. A file downloaded with a browser carries a quarantine mark that
  `xattr -d com.apple.quarantine <file>` removes; `curl` downloads have none.

## Quick start

Run your tests with the JaCoCo agent as usual (this leaves `target/jacoco.exec`), then:

```text
java -jar fast-crap-cli-<version>-all.jar \
  --classes target/classes --exec target/jacoco.exec --threshold 30
```

```text
fast-crap 1.0.1 -- coverage: instruction, threshold: 30.0
Scored 412 methods: 3 above the threshold (0.7%), highest 156.0, CRAP load 24.6

   CRAP   CC  COVERAGE  METHOD
  156.0   12      0.0%  com.example.Order#price(Cart, int)
   39.1    8     21.4%  com.example.Order#lambda$price$0(Item)
   32.2    6     10.0%  com.example.Invoice#total()

HTML report: target/reports/fast-crap/index.html
FAILED: 3 methods above the threshold 30.0
```

Or in Maven:

```xml
<plugin>
  <groupId>tech.konnek.fast-crap</groupId>
  <artifactId>fast-crap-maven-plugin</artifactId>
  <version>1.0.1</version>
  <configuration>
    <threshold>30</threshold>
  </configuration>
</plugin>
```

```text
mvn verify fast-crap:check
```

## Using the command line

Download `fast-crap-cli-<version>-all.jar` (it bundles everything it needs) and run it with
Java 21 or newer.

| Flag | Repeatable | Meaning |
|---|---|---|
| `--classes <dir or jar>` | yes | compiled classes to score |
| `--exec <file>` | yes, merged | a JaCoCo coverage file |
| `--coverage-report <file>` | yes, added up | a PHPUnit Clover XML report, a Cobertura XML report or an Istanbul `coverage-final.json`, instead of `--classes` and `--exec` (see [PHP, JavaScript and TypeScript](#php-javascript-and-typescript)) |
| `--sources <dir>` | yes, in order | where the sources are when a coverage report names paths that do not exist here, such as a report written in a test container; only with `--coverage-report` (see [PHP, JavaScript and TypeScript](#php-javascript-and-typescript)) |
| `--threshold <number>` | no | **required**, above 0 -- there is no default |
| `--html <file>` | no | HTML report path, default `target/reports/fast-crap/index.html` |
| `--json <file>` | no | also write the JSON report there |
| `--xml <file>` | no | also write the crap4j-style XML report there |
| `--include <glob>` / `--exclude <glob>` | yes | which classes or files to score |
| `--coverage instruction\|line\|branch` | no | coverage measure, default `instruction` |
| `--help` | no | usage text |

Exit codes: `0` no method above the threshold, `1` at least one above, `2` the input was wrong
(the message is on the error stream and nothing is scored).

Several `--exec` files are merged: a method counts as covered where any of them ran it, so unit
tests and integration-test lanes can be scored together.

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
  <version>1.0.1</version>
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
| `coverageReports` | none; Clover XML, Cobertura XML or Istanbul `coverage-final.json` files to score instead of `classesDirectories` and `execFiles` (see [PHP, JavaScript and TypeScript in a Maven build](#php-javascript-and-typescript-in-a-maven-build)) |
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

### PHP, JavaScript and TypeScript in a Maven build

A build that also runs the frontend's tests (for example through `frontend-maven-plugin`) gates the
frontend in a second execution, with its own threshold and its own HTML page, so that
`BUILD FAILURE` names the target that failed:

```xml
<plugin>
  <groupId>tech.konnek.fast-crap</groupId>
  <artifactId>fast-crap-maven-plugin</artifactId>
  <version>1.0.1</version>
  <executions>
    <execution>
      <id>java</id>
      <goals><goal>check</goal></goals>
      <configuration><threshold>30</threshold></configuration>
    </execution>
    <execution>
      <id>frontend</id>
      <goals><goal>check</goal></goals>
      <configuration>
        <threshold>20</threshold>
        <coverageReports><coverageReport>frontend/coverage/coverage-final.json</coverageReport></coverageReports>
        <htmlReport>${project.build.directory}/reports/fast-crap-frontend/index.html</htmlReport>
      </configuration>
    </execution>
  </executions>
</plugin>
```

- An execution with `coverageReports` scores those reports and nothing else; it takes `threshold`,
  `coverage`, `includes`, `excludes`, `sources`, `missingCoverage` and the report files as above. The
  command-line flags it corresponds to are in [PHP, JavaScript and
  TypeScript](#php-javascript-and-typescript), and its messages name the parameters instead
  (`sources`, `excludes`).
- `coverageReports` with `classesDirectories` or `execFiles` in one execution fails the build:
  `fast-crap: give either classesDirectories/execFiles or coverageReports in one execution; add one
  execution per target, each with its own threshold`. `sources` without `coverageReports` fails with
  `fast-crap: sources goes with coverageReports`, a `sources` entry that is not a directory with
  `fast-crap: sources <path> is not a directory`, and an empty element in `includes`, `excludes`,
  `sources`, `coverageReports`, `classesDirectories` or `execFiles` with `fast-crap: <parameter> has an empty entry`.
- A report that does not exist fails the build (`fast-crap: coverage report <path> does not exist`),
  whatever `missingCoverage` says, unless every report is absent and `missingCoverage` is `skip`:
  then the execution logs `fast-crap: no coverage report at <paths>; execution skipped` and does
  nothing.
- Paths in the log, the reports and the globs are relative to the module's base directory, so a
  build started in the parent directory and one started in the module show and match the same
  `src/cart.js`. A relative `sources` entry or path in a report is read from the base directory.
- A module with `pom` packaging is scored when it names `coverageReports`; without them it is
  skipped as before.
- Warnings (a file that does not parse, a Cobertura report counted by lines) are logged before the
  summary, one per line.
- `report` writes its page to a fixed place (`target/reports/fast-crap/index.html`), so a module can
  run one `report` execution. Gate the second target with `check` and its own `htmlReport`, as in the
  example.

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
      <version>1.0.1</version>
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

## Reports

- **Console** -- the summary and every method above the threshold, worst first.
- **HTML** (default) -- one self-contained page: every scored method, sortable by any column,
  filterable by name, methods above the threshold in red.
- **JSON** -- for dashboards and CI tooling; snake_case properties, methods worst first:

  ```json
  {
    "tool": "fast-crap",
    "version": "1.0.1",
    "coverage_kind": "instruction",
    "threshold": 30.0,
    "summary": { "methods": 412, "methods_above_threshold": 3, "percent_above_threshold": 0.7,
                 "highest_crap": 156.0, "crap_load": 24.6 },
    "methods": [ { "class": "com.example.Order", "method": "price",
                   "descriptor": "(Lcom/example/Cart;I)D",
                   "display_name": "com.example.Order#price(Cart, int)",
                   "complexity": 12, "coverage": 0.0, "crap": 156.0, "crap_load": 12.4,
                   "above_threshold": true } ]
  }
  ```

- **crap4j XML** -- the `crap_result` format crap4j wrote, for tools that already read crap4j
  results. Coverage there is a percentage (0-100), as crap4j wrote it; numbers are written with a
  dot and two decimals, except `crapLoad` and a whole `crapThreshold`, which are whole numbers
  because crap4j's readers parse them as integers (the load is rounded to the nearest). `project`
  is the working directory's name (command line) or the Maven `artifactId`; `fullMethod` is the
  method as fast-crap names it, without its class (`price(Cart, int)`).
  Left out, because fast-crap has nothing to put there: `testClassDirectories`,
  `sourceDirectories`, `libClasspaths`, the `global...` benchmark figures (`globalAverage`,
  `globalCraploadAverage`, `globalCrapMethodAverage`, `globalTotalMethodAverage` and their four
  `...Diff` counterparts) and `shareStatsUrl`.

## How the score is calculated

### The formula

For one method with cyclomatic complexity `comp` and coverage `cov` (a ratio from 0 to 1):

```text
CRAP(m) = comp(m)^2 * (1 - cov(m))^3 + comp(m)
```

| Coverage | The formula becomes | What it means |
|---|---|---|
| fully covered (`cov = 1`) | `CRAP = comp` | a tested method never scores below its own complexity |
| not covered at all (`cov = 0`) | `CRAP = comp^2 + comp` | complexity hurts quadratically |
| in between | `comp^2 * (1 - cov)^3 + comp` | coverage enters cubed, so the first tests on a method lower its score fastest |

How complexity and coverage move the score -- read a row to see what tests do, a column to see what
complexity does (**bold**: above crap4j's classic threshold 30):

| comp ↓ · cov → | 0% | 25% | 50% | 75% | 90% | 100% | Coverage needed for ≤ 30 |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 2.0 | 1.4 | 1.1 | 1.0 | 1.0 | 1.0 | none |
| 2 | 6.0 | 3.7 | 2.5 | 2.1 | 2.0 | 2.0 | none |
| 3 | 12.0 | 6.8 | 4.1 | 3.1 | 3.0 | 3.0 | none |
| 5 | 30.0 | 15.5 | 8.1 | 5.4 | 5.0 | 5.0 | none |
| 6 | **42.0** | 21.2 | 10.5 | 6.6 | 6.0 | 6.0 | 13% |
| 8 | **72.0** | **35.0** | 16.0 | 9.0 | 8.1 | 8.0 | 30% |
| 10 | **110.0** | **52.2** | 22.5 | 11.6 | 10.1 | 10.0 | 42% |
| 12 | **156.0** | **72.8** | 30.0 | 14.2 | 12.1 | 12.0 | 50% |
| 15 | **240.0** | **109.9** | **43.1** | 18.5 | 15.2 | 15.0 | 60% |
| 20 | **420.0** | **188.8** | **70.0** | 26.2 | 20.4 | 20.0 | 71% |
| 25 | **650.0** | **288.7** | **103.1** | **34.8** | 25.6 | 25.0 | 80% |
| 30 | **930.0** | **409.7** | **142.5** | **44.1** | **30.9** | 30.0 | 100% |
| 31 | **992.0** | **436.4** | **151.1** | **46.0** | **32.0** | **31.0** | never |

Worked examples:

| Method | comp | cov | Calculation | CRAP |
|---|---|---|---|---|
| `Order#price` | 12 | 0.0 | 12^2 * 1^3 + 12 = 144 + 12 | 156.0 |
| `Order#lambda$price$0` | 8 | 0.214 | 8^2 * 0.786^3 + 8 = 64 * 0.4856 + 8 | 39.1 |
| `Invoice#total` | 6 | 0.10 | 6^2 * 0.9^3 + 6 = 36 * 0.729 + 6 | 32.2 |
| `Cart#add` | 2 | 1.0 | 2^2 * 0^3 + 2 | 2.0 |

What it takes to stay under 30: a method with complexity 5 or less passes even untested
(5^2 + 5 = 30, and a score *equal* to the threshold passes); complexity 6 needs at least about
13% coverage; complexity 31 or more fails however well it is tested.

### The threshold

You always choose it -- there is no default. crap4j's classic value is 30; stricter teams use
values as low as 6. A method fails when its score is **strictly above** the threshold.

### Complexity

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

### Coverage

Coverage comes from your `jacoco.exec` files, read with JaCoCo's own analyzer, so it matches
JaCoCo's numbers exactly.

| `--coverage` | Ratio | A method without any |
|---|---|---|
| `instruction` (default) | covered bytecode instructions / instructions | -- |
| `line` | covered lines / lines (a partly covered line counts) | classes without line numbers are an error |
| `branch` | covered branches / branches | no branches: 1.0 if the method ran at all, else 0.0 |

A class that appears in no coverage file was never loaded by the tests: its methods have
coverage 0.

### Which methods are scored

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

### Summary figures

- **CRAP load** -- crap4j's estimate of the work needed to bring the code under the threshold.
  For each method above the threshold `comp * (1 - cov) + comp / threshold`, summed. In the
  example: `12.4 + 6.55 + 5.6 = 24.6`.
- **% above threshold** -- methods above the threshold / methods scored * 100 (3 / 412 = 0.7%).
- **Highest** -- the worst single score.

## PHP, JavaScript and TypeScript

PHP is scored from the Clover XML report PHPUnit writes and the `.php` sources it names;
JavaScript and TypeScript from the Istanbul `coverage-final.json` and the `.js`, `.mjs`, `.cjs`,
`.jsx` and `.ts`, `.mts`, `.cts`, `.tsx` sources it names. The sources are parsed with ANTLR grammars, so
neither PHP nor Node is needed to score.

Score them with the native binary, which needs no Java (see [Installation](#installation) for the download and
the checksum check). Each release has one binary per platform:

| Platform | Binary |
|---|---|
| Linux x64 (glibc: Debian, Ubuntu, Fedora, the `php` and `node` images; not Alpine) | `fast-crap-<version>-linux-x64` |
| macOS Apple silicon | `fast-crap-<version>-macos-arm64` |
| Windows x64 | `fast-crap-<version>-windows-x64.exe` |

Every variant on every platform -- a Clover report (PHPUnit), an Istanbul report (Vitest, Jest, c8, nyc), a
Cobertura report, branch coverage, and a report written inside a container:

```text
# Linux
./fast-crap-<version>-linux-x64 --coverage-report build/clover.xml --threshold 30
./fast-crap-<version>-linux-x64 --coverage-report coverage/coverage-final.json --threshold 30
./fast-crap-<version>-linux-x64 --coverage-report build/cobertura.xml --threshold 30
./fast-crap-<version>-linux-x64 --coverage-report coverage/coverage-final.json --coverage branch --threshold 30
./fast-crap-<version>-linux-x64 --coverage-report build/clover.xml --sources . --threshold 30

# macOS
./fast-crap-<version>-macos-arm64 --coverage-report build/clover.xml --threshold 30
./fast-crap-<version>-macos-arm64 --coverage-report coverage/coverage-final.json --threshold 30
./fast-crap-<version>-macos-arm64 --coverage-report build/cobertura.xml --threshold 30
./fast-crap-<version>-macos-arm64 --coverage-report coverage/coverage-final.json --coverage branch --threshold 30
./fast-crap-<version>-macos-arm64 --coverage-report build/clover.xml --sources . --threshold 30
```

```text
# Windows (PowerShell)
.\fast-crap-<version>-windows-x64.exe --coverage-report build\clover.xml --threshold 30
.\fast-crap-<version>-windows-x64.exe --coverage-report coverage\coverage-final.json --threshold 30
.\fast-crap-<version>-windows-x64.exe --coverage-report build\cobertura.xml --threshold 30
.\fast-crap-<version>-windows-x64.exe --coverage-report coverage\coverage-final.json --coverage branch --threshold 30
.\fast-crap-<version>-windows-x64.exe --coverage-report build\clover.xml --sources . --threshold 30
```

The examples below use the Linux binary; the other two take the same flags.

```text
phpunit --coverage-clover build/clover.xml
./fast-crap-<version>-linux-x64 --coverage-report build/clover.xml --threshold 30
```

Every JavaScript or TypeScript test runner that can write Istanbul's `json` reporter works; the
file is `coverage-final.json`:

```text
npx vitest run --coverage --coverage.reporter=json
npx jest --coverage --coverageReporters=json
npx c8 --reporter=json npm test
npx nyc --reporter=json npm test
./fast-crap-<version>-linux-x64 --coverage-report coverage/coverage-final.json --threshold 30
```

A team whose pipeline already writes Cobertura XML can score from that file instead, for PHP,
JavaScript and TypeScript; PHPUnit and the `cobertura` reporters of Vitest, Jest, c8 and nyc write it:

```text
phpunit --coverage-cobertura build/cobertura.xml
npx vitest run --coverage --coverage.reporter=cobertura
npx jest --coverage --coverageReporters=cobertura
npx c8 --reporter=cobertura npm test
npx nyc --reporter=cobertura npm test
./fast-crap-<version>-linux-x64 --coverage-report build/cobertura.xml --threshold 30
```

Under `--coverage instruction`, a Cobertura report counts lines, not statements, so each Cobertura
report gives one warning on the error stream, before the header: `fast-crap: build/cobertura.xml is a
Cobertura report, which has no statements; its files are scored by line coverage`. `--coverage line`
and `--coverage branch` give no such warning. Clover, Cobertura and Istanbul reports can be given in
one run.

`--coverage` says what a function's coverage counts in a report:

| `--coverage` | Ratio | A function without any |
|---|---|---|
| `instruction` (default) | covered statements / statements (Cobertura: lines) | 1.0 if the function ran, else 0.0 |
| `line` | covered lines / lines: a line is covered when any statement on it ran | 1.0 if the function ran, else 0.0 |
| `branch` | covered branches / branches | no branches: 1.0 if the function ran, else 0.0 |

A function whose call count is 0 scores 0% under every kind, and a function with no branches and no
call count in the report (nothing says it ran) scores 0% under `branch`. A report with no branch
entry at all (PHPUnit's Clover and Cobertura, an Istanbul report without `branchMap`) gives one
warning per report, before the header, when `--coverage branch` is asked for: `fast-crap:
build/clover.xml has no branch coverage; its functions score 100% if called, else 0%`. Its functions
then score all or nothing; a report with branches in only some files gives no warning.

A pipeline that runs the tests in a container writes a report that names the sources by the
container's paths (`/app/src/Parser.php`), which do not exist on the runner. `--sources <dir>` says
where the sources are on this machine:

```text
docker run --rm -v "$PWD:/app" -w /app php:8.3 vendor/bin/phpunit --coverage-clover build/clover.xml
./fast-crap-<version>-linux-x64 --coverage-report build/clover.xml --sources . --threshold 30
```

- A path the report names that is a file on this machine is used as it is, `--sources` or not.
  Otherwise each `--sources` directory is tried in the order given, with the named path cut from
  the left one directory at a time (`/app/src/Parser.php`, `app/src/Parser.php`, `src/Parser.php`,
  `Parser.php`): the first file found is the source. Only files match, never directories. A file
  found nowhere stops the run: `fast-crap: <report> names /app/src/Parser.php, which does not
  exist here or under --sources <dir>`. A file of an extension fast-crap does not read is skipped
  with its warning and never looked up. Two names of one file (`/app/src/A.php` and
  `/ci/src/A.php`) are one file: their counts are added up.
- A directory that is a symbolic link keeps the path it was given in the row names.
- A named path that is still on this machine wins: a stale copy of the sources there (an image
  built with `COPY . /app`) is scored instead of the checkout under `--sources`.
- The cut-down path can be short: a report naming `/app/vendor/lib/A.php` falls back to
  `A.php` under the directory, which may be an unrelated file. Give the directory whose layout
  matches the container's.
- A Cobertura report names a file by its `<source>` joined to the `filename`, and `--sources`
  re-roots that path like any other. With several `<source>`s the join that exists here is the
  named path, else the first join is: a file that lives under a later `<source>` is looked up by
  the first join's path, cut from the left as above, and may not be found.
- Windows paths in a report (`C:\app\src\A.php`) are not read; CI runs on Linux only.
- `--sources` goes with `--coverage-report` only; with `--classes` and `--exec` it is refused.

- `--coverage-report` replaces `--classes` and `--exec`; a run gives either those two or one or
  more reports, never both. Several reports naming the same file are added up. Each report is
  read as given (relative to the working directory) and must name the sources by a path that
  exists on this machine, or one that `--sources` re-roots.
- A file the report does not name is not scored: turn on PHPUnit's "include uncovered files"
  (the `<source>` list in `phpunit.xml`) so untested files appear in the report and score as
  uncovered instead of being missing.
- A source path below the working directory is shown relative to it, any other one absolute,
  with `/` separators.
- `--include` and `--exclude` globs match that shown path, with `/` as the separator: `*` is any run of
  characters except `/`, `**` any run including `/`, `?` one character except `/`, and a `**/` at the
  start or after a `/` matches zero or more directories (`src/**/*.ts` matches `src/a.ts`,
  `**/generated/**` matches `generated/a.ts`). The path is the one the file is found at: a report
  written in a container (`/app/src/A.php`) with `--sources .` is matched as `src/A.php`. A file that is
  never found (a `.vue` file, or one that exists nowhere) is matched on the path the report names, so
  write its glob as `**/gen/**` or absolute. Everything else in a glob is literal and case-sensitive:
  no leading `./`, no normalising, and it never matches a namespace or a row name. An excluded file is
  not read or parsed: no `(not parsed)` row, no warning, no error for a file that exists nowhere.
  On Windows, `java.exe` may expand an unquoted `*` in `--include` or `--exclude` before fast-crap sees
  it, so use the native binary for path globs there.
- A file whose first comment before any code contains `@generated` is left out without any flag, with
  no row and no warning: a licence header or `/* eslint-disable */` may come first and a shebang is
  skipped, but `declare(strict_types=1);` is code, so put the marker above it. HTML comments do not
  count. Generators that write no such marker (openapi-generator, openapi-typescript, Prisma,
  ts-proto) need `--exclude`.
- A file that does not parse is one row `<path> (not parsed)` with a CRAP score of ten times the
  threshold, plus a warning on the error stream; leave such a file out of the report.
- Every function with a body is one row: functions, methods, constructors, closures and arrow
  functions. Rows are named `App\Service\Parser::parse`, `App\format_price`,
  `App\Service\Parser::mapper$closure@31`, `App\Service\Parser::doubler$arrow@36`.
- Complexity is 1 for the function plus one for each `if`, `elseif`, `while`, `do-while`, `for`
  with a condition, `foreach`, `&&` / `and`, `||` / `or`, `?:` (full and short), `??`, `??=`,
  `?->`, each `case` of a `switch` (labels sharing a body count once) and each `match` arm other
  than `default`. `catch`, `finally`, `xor` and default parameter values are not counted; a
  nested function is its own row and does not add to its parent.
- Coverage is statement coverage: the covered statements of the function over all of them. A
  function with no statements is 1.0 when it was called, else 0.0.
- A function whose call count in the report is 0 scores 0% coverage, whatever its statements
  say. A function called at least once is scored by its statements.

Clover:

- A `type="cond"` line is a statement and a line with its `count`, and has `truecount + falsecount`
  branches of which `truecount` are hit; istanbul-reports writes it (Vitest, Jest, c8, nyc), PHPUnit
  does not.
- A file is named by its `path` attribute when it has one (istanbul-reports writes `name="cart.js"
  path="/app/src/cart.js"`), else by `name`. That writer has no `type="method"` lines, so a function
  has no call count there: one without statements or branches scores 0%.

Cobertura:

- The report is recognised by its root `coverage` whose first child is `sources` or `packages`;
  a `DOCTYPE` (istanbul-reports writes one naming a DTD URL) is ignored and nothing is fetched.
- Each `<class filename>` is joined to the `<sources><source>` entries in order and the first
  path that exists is used; a relative `<source>`, or a `filename` with no `<sources>`, is read
  from the working directory.
- The statements of a function are the `<line>`s of its class's `<lines>` that it holds; a
  `<method>`'s lines only give its call count: its first `<line>`. A function with 0 hits scores
  0%, whatever its lines say. A `<line>` counts as a line whatever its `branch` attribute says.
- `--coverage branch` reads `condition-coverage="50% (1/2)"` on any `<line>` of a class's `<lines>`
  as 2 branches of which 1 is hit: the `(covered/total)` is read, the percent is not, and `(0/0)` is
  no branch. A value that is not `<percent> (<covered>/<total>)` with covered at most total and at
  most 18 digits each is a read error. A `<method>`'s lines and nested `<conditions>` are not read.
  Cobertura says how many branches of a line ran, not which: two reports of one line give the larger
  count, not their union.
- Lines carry no columns, so a line's count goes to every innermost function that holds the line.
  Three limits follow, and the Istanbul `coverage-final.json` avoids them for JavaScript and
  TypeScript: an outer one-line function that holds a nested one gets no count and scores 0%;
  functions that start on one line share the line's call; and a method whose every line holds a
  nested function (a PHP `return fn ($x) => $x;` as its only line) scores 0%, because its first
  line, the call, goes to the nested function.

JavaScript:

- Every function with a body is one row: declarations, methods, getters and setters,
  constructors, generators, async functions, function expressions and arrow functions. Rows are
  named after what JavaScript's `Function.name` gives: `src/cart.js#Cart.total`,
  `src/cart.js#Cart.get count`, `src/format.js#formatPrice`, and `$arrow@14` / `$function@14` for
  an anonymous function (`:<column>` is added when two functions on a line would share a name),
  nested below the function that holds them: `src/cart.js#Cart.total$arrow@13`. A computed key
  keeps its raw text: `[Symbol.iterator]() {}` in `Cart` is `src/cart.js#Cart.[Symbol.iterator]`.
- Complexity is 1 for the function plus one for each `if`, `while`, `do-while`, `for` with a
  condition, `for-in`, `for-of`, `&&`, `||`, `?:`, `??`, `&&=`, `||=`, `??=`, each `?.`, and each
  group of `case` labels of a `switch` (`default` counts nothing). `catch`, `finally` and default
  parameter values are not counted; a nested function is its own row and does not add to its
  parent. Class field initializers and `static { }` blocks are not functions and add no row.
- Coverage is Istanbul's statement coverage; a function without statements takes its call
  count from `fnMap`. A count is attributed to the function that holds its line and column.
  The V8-based providers (Vitest's `v8`, c8) write every statement as a whole line and leave out
  the arrow callbacks that sit inside another function; all functions on a line then share that
  line's statements. Vitest's `istanbul` provider, Jest and nyc write exact positions.
- `--coverage line` takes a function's lines from its statements: the lines they start on, a line
  being covered when any statement on it ran. A statement is held by the innermost function around
  its start, so two functions on one line each get their own.
- `--coverage branch` reads `branchMap` and `b`: every count of `b` is one branch (an `if`'s two
  arms, each `case`, the operands of `&&`, `||` and `??`, `?:`, a default parameter), held by the
  function around the start of its construct, `branchMap[].loc.start`. A branch that starts exactly
  where a function starts is that function's. The V8-based providers (Vitest 3's `v8`, Jest with
  `coverageProvider: 'v8'`, c8) write blocks, not arms: a function body is one block, so a function
  with no `if` has one branch, hit when it ran. Vitest 4's `v8` provider and the babel-based ones
  (Vitest's `istanbul` provider, Jest, nyc) write the arms and their kinds.
- A function whose call count in `f` is 0 scores 0% coverage, whatever its statements say: the
  V8-based providers mark the declaration line of a one-line function as run even when the
  function never was. A function called at least once is scored by its statements.
- Lines end at `\n`, `\r\n` and `\r` (U+2028 and U+2029 are not line ends). Babel-based and V8
  providers count those two characters differently, so a source that contains them can have its
  counts attributed a line off.
- React: `.jsx` files are read, and JSX is read in every JavaScript extension (`.js`, `.mjs`, `.cjs`
  too). A `<` where an expression starts is a tag (elements, fragments, attributes, `{...}`
  children and spread); after an operand it stays a comparison (`a < b`, `x++ < y`). JSX adds
  nothing to the complexity, its `{...}` expressions count as usual (`{open && <Menu />}` is one
  decision), and a component is named like any function (`src/Menu.jsx#Menu`, an inline handler
  `src/Menu.jsx#Menu$arrow@11`). Text in JSX is no code.
- A regular expression after a `)` (`if (x) /re/.test(y)`) and HTML comments (`<!--`) are not
  parsed; such a file is a `(not parsed)` row. Excluded with `--exclude`, it is left out. So is
  JSX that is not well formed: a closing tag that does not match, a bare `>` or `}` in JSX
  text, or more than 500 levels of nested elements.
- A `[` that starts a line right after an expression (a member index or a new statement) can make
  parsing slow; a file that takes longer than 10 s is a `(not parsed)` row.
- The Jackson streaming parser reads the report; it is bundled in the `-all` jar under
  `tech.konnek.fastcrap.shaded.com.fasterxml.jackson.core`.

TypeScript (`.ts`, `.mts`, `.cts`, `.tsx`) is scored like JavaScript, with the rows, names and complexity
above, plus:

- A `.d.ts` file has no rows. Overload signatures, abstract methods, interface members and
  `declare`d functions have no body and add no row; an overloaded function is the one row of its
  implementation. Type-level syntax (annotations, generics, `as`, `satisfies`, `!`, conditional
  and mapped types) adds nothing to the complexity and is no function.
- An arrow function held by a class field is named after the field (`src/cart.ts#Cart.onClick`);
  a member of a `namespace` is named under it (`src/shop.ts#Shop.Cart.pay`).
- A decorator's line is not the line of the method it decorates: the row starts at the member.
- Vitest's `v8` provider remaps the counts to the `.ts` source; keep source-map remapping on. A
  report that names `dist/*.js` scores the compiled JavaScript, with JavaScript's names.
- Not parsed (a `(not parsed)` row; leave the file out with `--exclude`): a nested generic closed
  by `>>=` (`let v: Array<Array<number>>= [];` -- write a space before the `=`), a regular
  expression after a `)` or `!` (`if (x) /re/.test(y);`, `if (ok) !/re/.test(s);`). `let` is
  always a keyword, as in strict mode.
- A `.tsx` file is read with JSX (as above, typed: `<Select<Item> items={items} />` and
  `useState<Item | null>(null)` parse). As in `tsc`, JSX is read only in `.tsx`: in a `.ts`,
  `.mts` or `.cts` file `<div />` is not parsed, and a `<T>x` cast is read only there. In a `.tsx`
  file a generic arrow function takes the comma form, `<T,>(p: P<T>) => ...`, as `tsc` asks;
  a `<T>x` cast and a `<T>(x) => x` arrow are read as JSX and make the file a `(not parsed)` row;
  `<T = X>(...)`, `<_,>(...)`, `<$,>(...)` and `<const T,>(...)` arrows parse, as in `tsc`.
- A `[` that starts a line right after an expression (a member index or a new statement) can make
  parsing slow; a file that takes longer than 10 s is a `(not parsed)` row. The same holds for
  JavaScript.

## How it works inside

![How fast-crap scores a build: read classes, read coverage, measure, score, report](docs/images/how-it-works.svg)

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

Code layout (details in [`agents/MODULES.md`](agents/MODULES.md)):

| Module | Artifact | Role |
|---|---|---|
| `scoring` | `fast-crap-cli` | reads classes and coverage, counts complexity, scores |
| `reports` | `fast-crap-cli` | console lines and the HTML / JSON / XML files |
| `cli` | `fast-crap-cli` | the `java -jar` entry point |
| `maven` | `fast-crap-maven-plugin` | the `check` and `report` goals |

## Building fast-crap

Requires JDK 21+ and Maven 3.9+.

```text
mvn verify
```

The build runs the tests, Checkstyle, PMD, SpotBugs, and a JaCoCo coverage floor (90% line, 85%
branch). CI also scores fast-crap with itself at threshold 6 and scans the full git history for
secrets with gitleaks. How the project is planned and built is described in
[`CLAUDE.md`](CLAUDE.md) and [`agents/`](agents/).

## License

Apache License 2.0.

Third-party code:

- The PHP grammar (`PhpLexer.g4`, `PhpParser.g4`) and `PhpLexerBase.java` come from
  [antlr/grammars-v4](https://github.com/antlr/grammars-v4/tree/390540080ace0921b04cb51532f9c1e9aec7ebb9/php)
  at commit `390540080ace0921b04cb51532f9c1e9aec7ebb9`, MIT License, Copyright (c) 2015-2020 Ivan
  Kochurkin, Positive Technologies; (c) 2019 Thierry Marianne; (c) 2019-2020 Student Main. The
  license text stays in the grammar files' headers. Local changes: `namespaceDeclaration` is
  tried first in `topStatement`; the `?->` operator is a token and a member access;
  parameter defaults are parsed as expressions (so `new` works in a default, PHP 8.1); an arrow
  function may be `static` and may declare a return type (`static fn (int $x): int => $x`);
  `PhpLexerBase` has a `package` line.
- The JavaScript grammar (`JavaScriptLexer.g4`, `JavaScriptParser.g4`) and `JavaScriptLexerBase.java`,
  `JavaScriptParserBase.java` come from
  [antlr/grammars-v4](https://github.com/antlr/grammars-v4/tree/390540080ace0921b04cb51532f9c1e9aec7ebb9/javascript/javascript)
  at commit `390540080ace0921b04cb51532f9c1e9aec7ebb9`, MIT License, Copyright (c) 2014 Bart Kiers and
  Alexandre Vitorelli; (c) 2017-2020 Ivan Kochurkin, Positive Technologies; (c) 2018 Juan Alvarez;
  (c) 2019 Student Main. The license text stays in the grammar files' headers. Local changes:
  `import.meta` is an expression; `&&=` and `||=` are tokens and assignment operators; the predicates
  of `HashBangLine` and `TemplateCloseBrace` stand after the characters they test, so that ANTLR
  caches the lexer's start state; JSX is read: `JavaScriptLexer.g4` has the `JsxOpen`, `JsxCloseBrace`
  rules and the `JSX_TAG` and `JSX_TEXT` modes, `JavaScriptParser.g4` the `jsxElement`, `jsxAttribute`,
  `jsxAttributeValue` and `jsxChild` rules; the two base classes have a `package` line, keep the JSX
  mode switch and the operand check (a token after `.` or `?.`, `of`, `from`, every number form and a
  closing tag end an operand) in the shared classes `ScriptLexerBase` and `ScriptParserBase`, and are
  otherwise unchanged; a trailing comma after the last formal parameter is allowed
  (`formalParameterList` in `JavaScriptParser.g4`); a number may end in a dot (`2.`,
  `DecimalLiteral`); and a backslash in a template takes the character after it
  (`TemplateStringAtom`), so an escaped backtick and an escaped `${` stay in the template.
- The TypeScript grammar (`TypeScriptLexer.g4`, `TypeScriptParser.g4`) and `TypeScriptLexerBase.java`,
  `TypeScriptParserBase.java` derive from the JavaScript grammar above
  ([antlr/grammars-v4](https://github.com/antlr/grammars-v4/tree/390540080ace0921b04cb51532f9c1e9aec7ebb9/javascript/javascript)
  at commit `390540080ace0921b04cb51532f9c1e9aec7ebb9`, MIT License, the same copyright lines, kept in
  the grammar files' headers), with fast-crap's TypeScript type layer added. They inherit the
  JavaScript patches above, JSX included (a generic tag, `<Select<Item> />`, is one raw
  `JsxTypeArguments` token); the TypeScript-only lexer changes are that a non-null `!` ends an
  operand, so the `/` after it is a division, that a `.tsx` file reads a `<` as a tag unless type
  parameters (`<T,>`, `<T = X>`, `<const T,>`, `<T extends U>`) or a type (after `as`, `satisfies`,
  `function`, `new`, in a type alias, or where a generic function type or a call signature follows)
  follow, that `>>` and `>>>` are not tokens, so nested type arguments close one `>` at a time, and
  that a `<<` is two `<` where it opens type arguments whose first type is a generic function type
  (`Array<<T>(x: T) => T>`; `LeftShiftArithmetic` in `TypeScriptLexer.g4`), and that a number may end
  in a dot (`2.`).
- The Jackson streaming parser (`jackson-core`, Apache License 2.0), bundled in the `-all` jar under
  `tech.konnek.fastcrap.shaded.com.fasterxml.jackson.core`.
- The ANTLR 4 runtime (BSD 3-Clause), bundled in the `-all` jar under
  `tech.konnek.fastcrap.shaded.org.antlr`.
