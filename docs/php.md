# fast-crap for PHP

PHP is scored from the Clover XML report PHPUnit writes and the `.php` sources it names. The sources are parsed with ANTLR
grammars, so neither PHP nor Node is needed to score.

## Using the command line

### The native binary

Score them with the native binary, which needs no Java (see [Installation](../README.md#installation) for the download and
the checksum check). Each [release](https://github.com/konnekde/fast-crap/releases/latest) has one binary per platform:

| Platform | Binary |
|---|---|
| Linux x64 (glibc: Debian, Ubuntu, Fedora, the `php` and `node` images; not Alpine) | `fast-crap-<version>-linux-x64` |
| macOS Apple silicon | `fast-crap-<version>-macos-arm64` |
| Windows x64 | `fast-crap-<version>-windows-x64.exe` |

The binary exits `1` when a function is above the threshold, which fails the CI step that runs it
([exit codes](../README.md#using-the-command-line)).

### Score a Clover report

PHPUnit writes the Clover report; score it on every platform:

```text
phpunit --coverage-clover build/clover.xml
```

```text
# Linux
./fast-crap-<version>-linux-x64 --coverage-report build/clover.xml --threshold 30

# macOS
./fast-crap-<version>-macos-arm64 --coverage-report build/clover.xml --threshold 30

# Windows (PowerShell)
.\fast-crap-<version>-windows-x64.exe --coverage-report build\clover.xml --threshold 30
```

### Score a Cobertura report

A team whose pipeline already writes Cobertura XML can score from that file instead;
PHPUnit writes it:

```text
phpunit --coverage-cobertura build/cobertura.xml
```

```text
# Linux
./fast-crap-<version>-linux-x64 --coverage-report build/cobertura.xml --threshold 30

# macOS
./fast-crap-<version>-macos-arm64 --coverage-report build/cobertura.xml --threshold 30

# Windows (PowerShell)
.\fast-crap-<version>-windows-x64.exe --coverage-report build\cobertura.xml --threshold 30
```

Under `--coverage instruction`, a Cobertura report counts lines, not statements, so each Cobertura
report gives one warning on the error stream, before the header: `fast-crap: build/cobertura.xml is a
Cobertura report, which has no statements; its files are scored by line coverage`. `--coverage line`
and `--coverage branch` give no such warning. Clover and Cobertura reports can be given in
one run.

### Reports written in a container

A pipeline that runs the tests in a container writes a report that names the sources by the
container's paths (`/app/src/Parser.php`), which do not exist on the runner. `--sources <dir>` says
where the sources are on this machine:

```text
docker run --rm -v "$PWD:/app" -w /app php:8.4.28-cli vendor/bin/phpunit --coverage-clover build/clover.xml
```

Then score the report with `--sources` set to where the sources are on this machine:

```text
# Linux
./fast-crap-<version>-linux-x64 --coverage-report build/clover.xml --sources . --threshold 30

# macOS
./fast-crap-<version>-macos-arm64 --coverage-report build/clover.xml --sources . --threshold 30

# Windows (PowerShell)
.\fast-crap-<version>-windows-x64.exe --coverage-report build\clover.xml --sources . --threshold 30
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
- Windows paths in a report (`C:\app\src\A.php`) are not read.
- `--sources` goes with `--coverage-report` only; with `--classes` and `--exec` it is refused.

### Reading a report

- Several reports naming the same file are added up. Each report is read as given (relative to the
  working directory) and must name the sources by a path that exists on this machine, or one that
  `--sources` re-roots.
- A file the report does not name is not scored: turn on PHPUnit's "include uncovered files"
  (the `<source>` list in `phpunit.xml`) so untested files appear in the report and score as
  uncovered instead of being missing.
- A source path below the working directory is shown relative to it, any other one absolute,
  with `/` separators.

### Path globs

- `--include` and `--exclude` globs match that shown path, with `/` as the separator: `*` is any run of
  characters except `/`, `**` any run including `/`, `?` one character except `/`, and a `**/` at the
  start or after a `/` matches zero or more directories (`src/**/*.php` matches `src/a.php`,
  `**/generated/**` matches `generated/a.php`). The path is the one the file is found at: a report
  written in a container (`/app/src/A.php`) with `--sources .` is matched as `src/A.php`. A file that is
  never found (a `.phtml` file, or one that exists nowhere) is matched on the path the report names, so
  write its glob as `**/gen/**` or absolute. Everything else in a glob is literal and case-sensitive:
  no leading `./`, no normalising, and it never matches a namespace or a row name. An excluded file is
  not read or parsed: no `(not parsed)` row, no warning, no error for a file that exists nowhere.
  On Windows, `java.exe` may expand an unquoted `*` in `--include` or `--exclude` before fast-crap sees
  it, so use the native binary for path globs there.

### Generated files

- A file whose first comment before any code contains `@generated` is left out without any flag, with
  no row and no warning: a licence header may come first and a shebang is
  skipped, but `declare(strict_types=1);` is code, so put the marker above it. HTML comments do not
  count. Generators that write no such marker (openapi-generator) need `--exclude`.

### Files that do not parse

- A file that does not parse is one row `<path> (not parsed)` with a CRAP score of ten times the
  threshold, plus a warning on the error stream; leave such a file out of the report.
- The warning reads `fast-crap: cannot parse <path>:<line>:<column> (<reason>); scored as 10 x the threshold -- exclude it
  with --exclude`. `<reason>` is the parser's message for a syntax error, `took longer than 10 s` when a file passes the
  parser's 10 s budget, or `internal error: <exception>` when something unexpected goes wrong while a file is read.

### Rows

- Every function with a body is one row: functions, methods, constructors, closures and arrow
  functions. Rows are named `App\Service\Parser::parse`, `App\format_price`,
  `App\Service\Parser::mapper$closure@31`, `App\Service\Parser::doubler$arrow@36`.

### Complexity

- Complexity is 1 for the function plus one for each `if`, `elseif`, `while`, `do-while`, `for`
  with a condition, `foreach`, `&&` / `and`, `||` / `or`, `?:` (full and short), `??`, `??=`,
  `?->`, each `case` of a `switch` (labels sharing a body count once) and each `match` arm other
  than `default`. `catch`, `finally`, `xor` and default parameter values are not counted; a
  nested function is its own row and does not add to its parent.

### Coverage

- Coverage is statement coverage: the covered statements of the function over all of them. A
  function with no statements is 1.0 when it was called, else 0.0.
- A function whose call count in the report is 0 scores 0% coverage, whatever its statements
  say. A function called at least once is scored by its statements.

`--coverage` says what a function's coverage counts in a report:

| `--coverage` | Ratio | A function without any |
|---|---|---|
| `instruction` (default) | covered statements / statements (Cobertura: lines) | 1.0 if the function ran, else 0.0 |
| `line` | covered lines / lines: a line is covered when any statement on it ran | 1.0 if the function ran, else 0.0 |
| `branch` | covered branches / branches | no branches: 1.0 if the function ran, else 0.0 |

A function whose call count is 0 scores 0% under every kind, and a function with no branches and no
call count in the report (nothing says it ran) scores 0% under `branch`. A report with no branch
entry at all (PHPUnit's Clover and Cobertura) gives one
warning per report, before the header, when `--coverage branch` is asked for: `fast-crap:
build/clover.xml has no branch coverage; its functions score 100% if called, else 0%`. Its functions
then score all or nothing; a report with branches in only some files gives no warning.

### Clover reports

- A `type="cond"` line is a statement and a line with its `count`, and has `truecount + falsecount`
  branches of which `truecount` are hit; PHPUnit does not write it.
- A file is named by its `path` attribute when it has one, else by `name`.
- A line that counts more than 10000 branches stops the run: `fast-crap: cannot read <report> (a line has
  truecount="<truecount>" and falsecount="<falsecount>", which count more than 10000 branches)`.

### Cobertura reports

- The report is recognised by its root `coverage` whose first child is `sources` or `packages`;
  a `DOCTYPE` is ignored and nothing is fetched.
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
  Three limits follow: an outer one-line function that holds a nested one gets no count and scores 0%;
  functions that start on one line share the line's call; and a method whose every line holds a
  nested function (a PHP `return fn ($x) => $x;` as its only line) scores 0%, because its first
  line, the call, goes to the nested function.
- A line that counts more than 10000 branches stops the run: `fast-crap: cannot read <report> (a line has
  condition-coverage="<value>", which counts more than 10000 branches)`.

## Using the Maven plugin

A build that also runs the PHP tests gates PHP in a second execution, with its own threshold and its own HTML page, so that
`BUILD FAILURE` names the target that failed. The tests write `build/clover.xml` before `check` runs in the `verify` phase:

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
      <id>php</id>
      <goals><goal>check</goal></goals>
      <configuration>
        <threshold>20</threshold>
        <coverageReports><coverageReport>build/clover.xml</coverageReport></coverageReports>
        <htmlReport>${project.build.directory}/reports/fast-crap-php/index.html</htmlReport>
      </configuration>
    </execution>
  </executions>
</plugin>
```

- An execution with `coverageReports` scores those reports and nothing else; it takes `threshold`,
  `coverage`, `includes`, `excludes`, `sources`, `missingCoverage` and the report files [as above](java.md#using-the-maven-plugin). The
  command-line flags it corresponds to are in [Using the
  command line](#using-the-command-line), and its messages name the parameters instead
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
  `src/Cart.php`. A relative `sources` entry or path in a report is read from the base directory.
- A module with `pom` packaging is scored when it names `coverageReports`; without them it is
  skipped [as before](java.md#using-the-maven-plugin).
- Warnings (a file that does not parse, a Cobertura report counted by lines) are logged before the
  summary, one per line.
- `report` writes its page to a fixed place (`target/reports/fast-crap/index.html`), so a module can
  run one `report` execution. Gate the second target with `check` and its own `htmlReport`, as in the
  example.
