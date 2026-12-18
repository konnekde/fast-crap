# fast-crap

fast-crap is an open-source (Apache 2.0) CRAP (Change Risk Anti-Patterns) metric tool. It scores every method of your Java code, and
every function of your PHP, JavaScript and TypeScript code, by how complex it is and how little your tests run it. Java is read
straight from the compiled class files and the `jacoco.exec` files your tests already leave behind; PHP, JavaScript and TypeScript
from the coverage report your test runner writes and the sources it names. It ships as a command-line jar, a native binary and a
Maven plugin.

Each language has its own page, so that you read only the rules of yours:

- [Java](docs/java.md) -- class files and `jacoco.exec`, on the command line and in a Maven build
- [PHP](docs/php.md) -- the Clover or Cobertura XML report PHPUnit writes
- [JavaScript](docs/javascript.md) -- the Istanbul `coverage-final.json` or the Cobertura XML report of Vitest, Jest, c8 and nyc,
  for `.js`, `.mjs`, `.cjs` and `.jsx` sources and the script blocks of `.vue` files
- [TypeScript](docs/typescript.md) -- the same reports, for `.ts`, `.mts`, `.cts` and `.tsx` sources and the `lang="ts"` and
  `lang="tsx"` script blocks of `.vue` files

- [What is the CRAP metric?](#what-is-the-crap-metric)
- [Why fast-crap](#why-fast-crap)
- [Installation](#installation)
- [Quick start](#quick-start)
- [Using the command line](#using-the-command-line)
- [Reports](#reports)
- [How the score is calculated](#how-the-score-is-calculated)
- [Building fast-crap](#building-fast-crap)
- [License](#license)
- Per language: [Java](docs/java.md), [PHP](docs/php.md), [JavaScript](docs/javascript.md), [TypeScript](docs/typescript.md)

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
- **PHP, JavaScript and TypeScript** are scored without a Java build: fast-crap reads the coverage report your test runner already
  writes (PHPUnit's Clover or Cobertura XML, the Istanbul `coverage-final.json`) and counts the complexity from the sources by
  reading them, so neither PHP nor Node is needed. A run scores one target, and every target has its own threshold: a backend and a
  frontend are not held to one number.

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
| Status | 2.0.1 on Maven Central | the original tool | -- |

## Installation

fast-crap is published to Maven Central; you do not need to clone or build it.

**Maven plugin.** Add it to the `<build><plugins>` of your `pom.xml`:

```xml
<plugin>
  <groupId>tech.konnek.fast-crap</groupId>
  <artifactId>fast-crap-maven-plugin</artifactId>
  <version>2.0.1</version>
</plugin>
```

`2.0.1` is the latest release on Maven Central; the newest version is listed on
[its Maven Central page](https://central.sonatype.com/artifact/tech.konnek.fast-crap/fast-crap-maven-plugin).
How to configure and run it: [Java](docs/java.md#using-the-maven-plugin), [PHP](docs/php.md#using-the-maven-plugin),
[JavaScript](docs/javascript.md#using-the-maven-plugin) and [TypeScript](docs/typescript.md#using-the-maven-plugin).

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
fast-crap 2.0.1 -- coverage: instruction, threshold: 30.0
Scored 412 methods: 3 above the threshold (0.7%), highest 156.0, CRAP load 24.6

   CRAP   CC  COVERAGE  METHOD
  156.0   12      0.0%  com.example.Order#price(Cart, int)
   39.1    8     21.4%  com.example.Order#lambda$price$0(Item)
   32.2    6     10.0%  com.example.Invoice#total()

HTML report: target/reports/fast-crap/index.html
FAILED: 3 methods above the threshold 30.0
```

Or in Maven: [Java, Using the Maven plugin](docs/java.md#using-the-maven-plugin).

For PHP, JavaScript and TypeScript, run your tests so that they write a coverage report, then give it to the native binary (every
operating system is on the language's page):

```text
phpunit --coverage-clover build/clover.xml
./fast-crap-<version>-linux-x64 --coverage-report build/clover.xml --threshold 30
```

PHP: [docs/php.md](docs/php.md).

```text
npx vitest run --coverage --coverage.reporter=json
./fast-crap-<version>-linux-x64 --coverage-report coverage/coverage-final.json --threshold 30
```

JavaScript: [docs/javascript.md](docs/javascript.md). TypeScript, with the same commands: [docs/typescript.md](docs/typescript.md).

## Using the command line

The flags below hold for every language, and the jar and the native binary take them alike. A run scores one target: Java classes
with their coverage files (`--classes` and `--exec`, see [Java](docs/java.md#using-the-command-line)), or the coverage reports of PHP,
JavaScript or TypeScript tests (`--coverage-report`).

| Flag | Repeatable | Meaning |
|---|---|---|
| `--coverage-report <file>` | yes, added up | a PHPUnit Clover XML report, a Cobertura XML report or an Istanbul `coverage-final.json`, instead of `--classes` and `--exec` (see [PHP](docs/php.md), [JavaScript](docs/javascript.md) and [TypeScript](docs/typescript.md)) |
| `--sources <dir>` | yes, in order | where the sources are when a coverage report names paths that do not exist here, such as a report written in a test container; only with `--coverage-report` (see [PHP](docs/php.md#reports-written-in-a-container), [JavaScript](docs/javascript.md#reports-written-in-a-container) and [TypeScript](docs/typescript.md)) |
| `--threshold <number>` | no | **required**, above 0 -- there is no default |
| `--html <file>` | no | HTML report path, default `target/reports/fast-crap/index.html` |
| `--json <file>` | no | also write the JSON report there |
| `--xml <file>` | no | also write the crap4j-style XML report there |
| `--include <glob>` / `--exclude <glob>` | yes | which classes or files to score |
| `--coverage instruction\|line\|branch` | no | coverage measure, default `instruction` |
| `--help` | no | usage text |

Exit codes: `0` no method above the threshold, `1` at least one above, `2` the input was wrong
(the message is on the error stream and nothing is scored).

Where each flag is explained: `--include` and `--exclude` take class patterns in a Java run ([Java](docs/java.md#class-patterns)) and
path globs in a report run ([PHP](docs/php.md#path-globs), [JavaScript](docs/javascript.md#path-globs), [TypeScript](docs/typescript.md));
`--coverage` says what a method's or function's coverage counts ([Java](docs/java.md#coverage), [PHP](docs/php.md#coverage),
[JavaScript](docs/javascript.md#coverage), [TypeScript](docs/typescript.md#coverage)).

- One target per run: `--coverage-report` replaces `--classes` and `--exec`; a run gives either those two or one or more reports, never both.
  The mix is refused: `fast-crap: --coverage-report cannot be combined with --classes or --exec; run fast-crap once per target, each with its own --threshold`.
- Warnings are written to the error stream, before the header, one per line.
- The header of a run on a Cobertura report, `fast-crap <version> -- coverage: instruction, threshold: 30.0`, says `coverage: instruction`
  under the default kind, although the report counts lines; with `--coverage line` or `--coverage branch` the header shows that kind.

Input that is refused ends the run with exit code `2` and its message on the error stream; nothing is scored:

- An empty value for `--include` or `--exclude`, in both kinds of run: `fast-crap: --include needs a value` (`fast-crap: --exclude needs a
  value`), followed by the usage text.
- An empty value for `--sources`: `fast-crap: --sources needs a value`, followed by the usage text. A value that is not a directory:
  `fast-crap: --sources <dir> is not a directory`. `--sources` with `--classes` and `--exec`: `fast-crap: --sources goes with --coverage-report,
  not with --classes and --exec`.
- A source file a report names that exists nowhere: `fast-crap: <report> names <path>, which does not exist; give --sources <dir> when the
  tests ran elsewhere`, or, when `--sources` is given, `fast-crap: <report> names <path>, which does not exist here or under --sources <dir>`.
- A report or a source file that cannot be read: `fast-crap: cannot read <file> (<cause>)`.

## Reports

- **Console** -- the summary and every method above the threshold, worst first.
- **HTML** (default) -- one self-contained page: every scored method, sortable by any column,
  filterable by name, methods above the threshold in red.
- **JSON** -- for dashboards and CI tooling; snake_case properties, methods worst first:

  ```json
  {
    "tool": "fast-crap",
    "version": "2.0.1",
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

Every method or function counts one for itself and one for each decision its language's syntax reads as one. Java is counted from the
bytecode ([Java](docs/java.md#complexity)); PHP, JavaScript and TypeScript are counted from the source ([PHP](docs/php.md#complexity),
[JavaScript](docs/javascript.md#complexity), [TypeScript](docs/typescript.md#rows-and-complexity)).

### Coverage

Coverage is the share of a method's or function's code that your tests ran, from 0 to 1. Java takes it from your `jacoco.exec` files
([Java](docs/java.md#coverage)); PHP, JavaScript and TypeScript take it from the coverage report your test runner writes
([PHP](docs/php.md#coverage), [JavaScript](docs/javascript.md#coverage), [TypeScript](docs/typescript.md#coverage)). `--coverage` chooses what
is counted: `instruction` (the default), `line` or `branch`.

### Summary figures

- **CRAP load** -- crap4j's estimate of the work needed to bring the code under the threshold.
  For each method above the threshold `comp * (1 - cov) + comp / threshold`, summed. In the
  example: `12.4 + 6.55 + 5.6 = 24.6`.
- **% above threshold** -- methods above the threshold / methods scored * 100 (3 / 412 = 0.7%).
- **Highest** -- the worst single score.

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
