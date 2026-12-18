# fast-crap for JavaScript

JavaScript is scored from the Istanbul `coverage-final.json` and the `.js`, `.mjs`, `.cjs` and `.jsx` sources it names, and
from the script blocks of the `.vue` files it names ([Vue](#vue)). The sources are parsed with ANTLR grammars, so neither PHP nor Node is needed to score.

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

### Score an Istanbul report

Every JavaScript or TypeScript test runner that can write Istanbul's `json` reporter works; the
file is `coverage-final.json`:

```text
npx vitest run --coverage --coverage.reporter=json
npx jest --coverage --coverageReporters=json
npx c8 --reporter=json npm test
npx nyc --reporter=json npm test
```

```text
# Linux
./fast-crap-<version>-linux-x64 --coverage-report coverage/coverage-final.json --threshold 30

# macOS
./fast-crap-<version>-macos-arm64 --coverage-report coverage/coverage-final.json --threshold 30

# Windows (PowerShell)
.\fast-crap-<version>-windows-x64.exe --coverage-report coverage\coverage-final.json --threshold 30
```

### Score a Cobertura report

A team whose pipeline already writes Cobertura XML can score from that file instead; the `cobertura` reporters of Vitest, Jest, c8 and nyc write it, as `coverage/cobertura-coverage.xml`:

```text
npx vitest run --coverage --coverage.reporter=cobertura
npx jest --coverage --coverageReporters=cobertura
npx c8 --reporter=cobertura npm test
npx nyc --reporter=cobertura npm test
```

```text
# Linux
./fast-crap-<version>-linux-x64 --coverage-report coverage/cobertura-coverage.xml --threshold 30

# macOS
./fast-crap-<version>-macos-arm64 --coverage-report coverage/cobertura-coverage.xml --threshold 30

# Windows (PowerShell)
.\fast-crap-<version>-windows-x64.exe --coverage-report coverage\cobertura-coverage.xml --threshold 30
```

Under `--coverage instruction`, a Cobertura report counts lines, not statements, so each Cobertura
report gives one warning on the error stream, before the header: `fast-crap: coverage/cobertura-coverage.xml is a
Cobertura report, which has no statements; its files are scored by line coverage`. `--coverage line`
and `--coverage branch` give no such warning. Clover, Cobertura and Istanbul reports can be given in
one run.

### Score branch coverage

`--coverage branch` scores a function by its branches (see [Coverage](#coverage)):

```text
# Linux
./fast-crap-<version>-linux-x64 --coverage-report coverage/coverage-final.json --coverage branch --threshold 30

# macOS
./fast-crap-<version>-macos-arm64 --coverage-report coverage/coverage-final.json --coverage branch --threshold 30

# Windows (PowerShell)
.\fast-crap-<version>-windows-x64.exe --coverage-report coverage\coverage-final.json --coverage branch --threshold 30
```

### Reports written in a container

A pipeline that runs the tests in a container writes a report that names the sources by the
container's paths (`/app/src/parser.js`), which do not exist on the runner. `--sources <dir>` says
where the sources are on this machine:

```text
docker run --rm -v "$PWD:/app" -w /app node:26.15.0 npx vitest run --coverage --coverage.reporter=json
```

Then score the report with `--sources` set to where the sources are on this machine:

```text
# Linux
./fast-crap-<version>-linux-x64 --coverage-report coverage/coverage-final.json --sources . --threshold 30

# macOS
./fast-crap-<version>-macos-arm64 --coverage-report coverage/coverage-final.json --sources . --threshold 30

# Windows (PowerShell)
.\fast-crap-<version>-windows-x64.exe --coverage-report coverage\coverage-final.json --sources . --threshold 30
```

- A path the report names that is a file on this machine is used as it is, `--sources` or not.
  Otherwise each `--sources` directory is tried in the order given, with the named path cut from
  the left one directory at a time (`/app/src/parser.js`, `app/src/parser.js`, `src/parser.js`,
  `parser.js`): the first file found is the source. Only files match, never directories. A file
  found nowhere stops the run: `fast-crap: <report> names /app/src/parser.js, which does not
  exist here or under --sources <dir>`. A file of an extension fast-crap does not read is skipped
  with its warning and never looked up. Two names of one file (`/app/src/a.js` and
  `/ci/src/a.js`) are one file: their counts are added up.
- A directory that is a symbolic link keeps the path it was given in the row names.
- A named path that is still on this machine wins: a stale copy of the sources there (an image
  built with `COPY . /app`) is scored instead of the checkout under `--sources`.
- The cut-down path can be short: a report naming `/app/lib/a.js` falls back to
  `a.js` under the directory, which may be an unrelated file. Give the directory whose layout
  matches the container's.
- A Cobertura report names a file by its `<source>` joined to the `filename`, and `--sources`
  re-roots that path like any other. With several `<source>`s the join that exists here is the
  named path, else the first join is: a file that lives under a later `<source>` is looked up by
  the first join's path, cut from the left as above, and may not be found.
- Windows paths in a report (`C:\app\src\a.js`) are not read.
- `--sources` goes with `--coverage-report` only; with `--classes` and `--exec` it is refused.

### Reading a report

- Several reports naming the same file are added up. Each report is read as given (relative to the
  working directory) and must name the sources by a path that exists on this machine, or one that
  `--sources` re-roots.
- A source path below the working directory is shown relative to it, any other one absolute,
  with `/` separators.

### Path globs

- `--include` and `--exclude` globs match that shown path, with `/` as the separator: `*` is any run of
  characters except `/`, `**` any run including `/`, `?` one character except `/`, and a `**/` at the
  start or after a `/` matches zero or more directories (`src/**/*.js` matches `src/a.js`,
  `**/generated/**` matches `generated/a.js`). The path is the one the file is found at: a report
  written in a container (`/app/src/a.js`) with `--sources .` is matched as `src/a.js`. A file that is
  never found (a `.svelte` file, or one that exists nowhere) is matched on the path the report names, so
  write its glob as `**/gen/**` or absolute. Everything else in a glob is literal and case-sensitive:
  no leading `./`, no normalising, and it never matches a namespace or a row name. An excluded file is
  not read or parsed: no `(not parsed)` row, no warning, no error for a file that exists nowhere.
  On Windows, `java.exe` may expand an unquoted `*` in `--include` or `--exclude` before fast-crap sees
  it, so use the native binary for path globs there.

### Generated files

- A file whose first comment before any code contains `@generated` is left out without any flag, with
  no row and no warning: a licence header or `/* eslint-disable */` may come first and a shebang is
  skipped. HTML comments do not
  count. Generators that write no such marker (openapi-generator, openapi-typescript, Prisma,
  ts-proto) need `--exclude`.

### Files that do not parse

- A file that does not parse is one row `<path> (not parsed)` with a CRAP score of ten times the
  threshold, plus a warning on the error stream; leave such a file out of the report.
- The warning reads `fast-crap: cannot parse <path>:<line>:<column> (<reason>); scored as 10 x the threshold -- exclude it
  with --exclude`. `<reason>` is the parser's message for a syntax error, `took longer than 10 s` when a file passes the
  parser's 10 s budget, or `internal error: <exception>` when something unexpected goes wrong while a file is read.
- A regular expression after a `)` (`if (x) /re/.test(y)`) and HTML comments (`<!--`) are not
  parsed; such a file is a `(not parsed)` row. Excluded with `--exclude`, it is left out. So is
  JSX that is not well formed: a closing tag that does not match, a bare `>` or `}` in JSX
  text, or more than 500 levels of nested elements.
- A `[` that starts a line right after an expression (a member index or a new statement) can make
  parsing slow; a file that takes longer than 10 s is a `(not parsed)` row.

### Rows

- Every function with a body is one row: declarations, methods, getters and setters,
  constructors, generators, async functions, function expressions and arrow functions. Rows are
  named after what JavaScript's `Function.name` gives: `src/cart.js#Cart.total`,
  `src/cart.js#Cart.get count`, `src/format.js#formatPrice`, and `$arrow@14` / `$function@14` for
  an anonymous function (`:<column>` is added when two functions on a line would share a name),
  nested below the function that holds them: `src/cart.js#Cart.total$arrow@13`. A computed key
  keeps its raw text: `[Symbol.iterator]() {}` in `Cart` is `src/cart.js#Cart.[Symbol.iterator]`.

### Complexity

- Complexity is 1 for the function plus one for each `if`, `while`, `do-while`, `for` with a
  condition, `for-in`, `for-of`, `&&`, `||`, `?:`, `??`, `&&=`, `||=`, `??=`, each `?.`, and each
  group of `case` labels of a `switch` (`default` counts nothing). `catch`, `finally` and default
  parameter values are not counted; a nested function is its own row and does not add to its
  parent. Class field initializers and `static { }` blocks are not functions and add no row.

### Coverage

`--coverage` says what a function's coverage counts in a report:

| `--coverage` | Ratio | A function without any |
|---|---|---|
| `instruction` (default) | covered statements / statements (Cobertura: lines) | 1.0 if the function ran, else 0.0 |
| `line` | covered lines / lines: a line is covered when any statement on it ran | 1.0 if the function ran, else 0.0 |
| `branch` | covered branches / branches | no branches: 1.0 if the function ran, else 0.0 |

A function whose call count is 0 scores 0% under every kind, and a function with no branches and no
call count in the report (nothing says it ran) scores 0% under `branch`. A report with no branch
entry at all (an Istanbul report without `branchMap`) gives one
warning per report, before the header, when `--coverage branch` is asked for: `fast-crap:
coverage/coverage-final.json has no branch coverage; its functions score 100% if called, else 0%`. Its functions
then score all or nothing; a report with branches in only some files gives no warning.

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

### React

- React: `.jsx` files are read, and JSX is read in every JavaScript extension (`.js`, `.mjs`, `.cjs`
  too). A `<` where an expression starts is a tag (elements, fragments, attributes, `{...}`
  children and spread); after an operand it stays a comparison (`a < b`, `x++ < y`). JSX adds
  nothing to the complexity, its `{...}` expressions count as usual (`{open && <Menu />}` is one
  decision), and a component is named like any function (`src/Menu.jsx#Menu`, an inline handler
  `src/Menu.jsx#Menu$arrow@11`). Text in JSX is no code.

### Vue

- A `.vue` single-file component is scored from its `<script>` and `<script setup>` blocks only, both when a file
  has both. The template and the styles are never parsed and never scored: a statement or a `v-if` branch that
  the report counts on a template line, and a function the template compiles to (an inline click handler), are held
  by no script function and make no row. A file without a script block has no rows and prints nothing.
- A row is named like any function (`src/Counter.vue#increment`, a computed arrow `src/Counter.vue#$arrow@35`), and
  its line and column, in a `(not parsed)` warning too, are those of the `.vue` file, as Vitest's `v8` provider
  reports them (`coverage.include: ['src/**/*.vue']`).
- A block without `lang`, or with `lang="js"` or `lang="jsx"`, is read as JavaScript (JSX included); `lang="ts"` and
  `lang="tsx"` are read as TypeScript, [see there](typescript.md#vue). `lang` may be written in double quotes, in
  single quotes or bare (`lang=ts`).
- Only root-level blocks count. A `<script>` inside `<template>` is template text, a `<style>` or a custom block
  (`<i18n>`, `<script-docs>`, `<SCRIPT>`) is raw text up to its closing tag, and `<!-- ... -->` is skipped. A
  `<script src="./a.js">` block contributes nothing: the file it names is scored on its own coverage entry.
- A file the run skips, with a warning and without stopping: a block in another language, `fast-crap: skipped <path>
  -- script lang "coffee" is not JavaScript or TypeScript`, and blocks that name different languages, `fast-crap:
  skipped <path> -- its script blocks use different languages`.
- A `.vue` file the report names that exists nowhere stops the run, as a missing `.js` file does (exit code 2; see
  [Reports written in a container](#reports-written-in-a-container)). Leave it out with `--exclude '**/*.vue'`.
- A script whose first comment says `@generated` is left out, as any [generated file](#generated-files).

### Clover reports

- A `type="cond"` line is a statement and a line with its `count`, and has `truecount + falsecount`
  branches of which `truecount` are hit; istanbul-reports writes it (Vitest, Jest, c8, nyc), PHPUnit
  does not.
- A file is named by its `path` attribute when it has one (istanbul-reports writes `name="cart.js"
  path="/app/src/cart.js"`), else by `name`. That writer has no `type="method"` lines, so a function
  has no call count there: one without statements or branches scores 0%.
- A line that counts more than 10000 branches stops the run: `fast-crap: cannot read <report> (a line has
  truecount="<truecount>" and falsecount="<falsecount>", which count more than 10000 branches)`.

### Cobertura reports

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
  nested function scores 0%, because its first
  line, the call, goes to the nested function.
- A line that counts more than 10000 branches stops the run: `fast-crap: cannot read <report> (a line has
  condition-coverage="<value>", which counts more than 10000 branches)`.

## Using the Maven plugin

A build that also runs the frontend's tests (for example through `frontend-maven-plugin`) gates the
frontend in a second execution, with its own threshold and its own HTML page, so that
`BUILD FAILURE` names the target that failed:

```xml
<plugin>
  <groupId>tech.konnek.fast-crap</groupId>
  <artifactId>fast-crap-maven-plugin</artifactId>
  <version>2.0.1</version>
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

The frontend's tests run in the same build with `frontend-maven-plugin`, bound to the `test` phase, so that
`frontend/coverage/coverage-final.json` exists before `check` runs in the `verify` phase. The `test` script of
`frontend/package.json` is `vitest run --coverage --coverage.reporter=json`:

```xml
<plugin>
  <groupId>com.github.eirslett</groupId>
  <artifactId>frontend-maven-plugin</artifactId>
  <version>2.0.2</version>
  <configuration>
    <workingDirectory>frontend</workingDirectory>
  </configuration>
  <executions>
    <execution>
      <id>install node and npm</id>
      <goals><goal>install-node-and-npm</goal></goals>
      <configuration><nodeVersion>v26.15.0</nodeVersion></configuration>
    </execution>
    <execution>
      <id>npm ci</id>
      <goals><goal>npm</goal></goals>
      <configuration><arguments>ci</arguments></configuration>
    </execution>
    <execution>
      <id>npm test</id>
      <goals><goal>npm</goal></goals>
      <phase>test</phase>
      <configuration><arguments>test</arguments></configuration>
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
  `src/cart.js`. A relative `sources` entry or path in a report is read from the base directory.
- A module with `pom` packaging is scored when it names `coverageReports`; without them it is
  skipped [as before](java.md#using-the-maven-plugin).
- Warnings (a file that does not parse, a Cobertura report counted by lines) are logged before the
  summary, one per line.
- `report` writes its page to a fixed place (`target/reports/fast-crap/index.html`), so a module can
  run one `report` execution. Gate the second target with `check` and its own `htmlReport`, as in the
  example.
