# fast-crap for TypeScript

TypeScript is scored from the Istanbul `coverage-final.json` and the `.ts`, `.mts`, `.cts` and `.tsx` sources it names, and
from the `lang="ts"` and `lang="tsx"` script blocks of the `.vue` files it names ([Vue](#vue)). The
sources are parsed with ANTLR grammars, so neither PHP nor Node is needed to score. Everything TypeScript shares with
JavaScript -- Cobertura reports, `--sources`, path globs, `@generated`, the coverage kinds, the Clover reading rules -- is on
[the JavaScript page](javascript.md#using-the-command-line); this page holds what is TypeScript's own.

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

### Score branch coverage

`--coverage branch` scores a function by its branches (rules: [Coverage](javascript.md#coverage)):

```text
# Linux
./fast-crap-<version>-linux-x64 --coverage-report coverage/coverage-final.json --coverage branch --threshold 30

# macOS
./fast-crap-<version>-macos-arm64 --coverage-report coverage/coverage-final.json --coverage branch --threshold 30

# Windows (PowerShell)
.\fast-crap-<version>-windows-x64.exe --coverage-report coverage\coverage-final.json --coverage branch --threshold 30
```

### Rows and complexity

TypeScript (`.ts`, `.mts`, `.cts`, `.tsx`) is scored like JavaScript, with the [rows](javascript.md#rows), names and [complexity](javascript.md#complexity) of the JavaScript page, plus:

- A `.d.ts` file has no rows. Overload signatures, abstract methods, interface members and
  `declare`d functions have no body and add no row; an overloaded function is the one row of its
  implementation. Type-level syntax (annotations, generics, `as`, `satisfies`, `!`, conditional
  and mapped types) adds nothing to the complexity and is no function.
- An arrow function held by a class field is named after the field (`src/cart.ts#Cart.onClick`);
  a member of a `namespace` is named under it (`src/shop.ts#Shop.Cart.pay`).
- A decorator's line is not the line of the method it decorates: the row starts at the member.

### Coverage

- Vitest's `v8` provider remaps the counts to the `.ts` source; keep source-map remapping on. A
  report that names `dist/*.js` scores the compiled JavaScript, with JavaScript's names.

### TSX

- A `.tsx` file is read with JSX (as [for JavaScript](javascript.md#react), typed: `<Select<Item> items={items} />` and
  `useState<Item | null>(null)` parse). As in `tsc`, JSX is read only in `.tsx`: in a `.ts`,
  `.mts` or `.cts` file `<div />` is not parsed, and a `<T>x` cast is read only there. In a `.tsx`
  file a generic arrow function takes the comma form, `<T,>(p: P<T>) => ...`, as `tsc` asks;
  a `<T>x` cast and a `<T>(x) => x` arrow are read as JSX and make the file a `(not parsed)` row;
  `<T = X>(...)`, `<_,>(...)`, `<$,>(...)` and `<const T,>(...)` arrows parse, as in `tsc`.

### Vue

- A `<script>` or `<script setup>` block of a `.vue` file with `lang="ts"` is read as TypeScript, without JSX (`<T>x`
  casts and `<T>(x: T) => x` arrows parse); with `lang="tsx"` it is read as a `.tsx` file, with JSX. A start tag
  such as `<script setup lang="ts" generic="T extends Record<string, unknown>">` ends at its first `>` outside quotes.
  The rest, from which blocks are read to what a missing `.vue` entry does, is on [the JavaScript page](javascript.md#vue).

### Files that do not parse

- A file that does not parse is a `(not parsed)` row, [as for JavaScript](javascript.md#files-that-do-not-parse).
- Not parsed (a `(not parsed)` row; leave the file out with `--exclude`): a nested generic closed
  by `>>=` (`let v: Array<Array<number>>= [];` -- write a space before the `=`), a regular
  expression after a `)` or `!` (`if (x) /re/.test(y);`, `if (ok) !/re/.test(s);`). `let` is
  always a keyword, as in strict mode.
- A `[` that starts a line right after an expression (a member index or a new statement) can make
  parsing slow; a file that takes longer than 10 s is a `(not parsed)` row. The same holds for
  JavaScript.
- The warning reads `fast-crap: cannot parse <path>:<line>:<column> (<reason>); scored as 10 x the threshold -- exclude it
  with --exclude`. `<reason>` is the parser's message for a syntax error, `took longer than 10 s` when a file passes the
  parser's 10 s budget, or `internal error: <exception>` when something unexpected goes wrong while a file is read.

## Using the Maven plugin

TypeScript is gated in a Maven build as JavaScript is: the Istanbul `coverage-final.json` of the project goes in
`coverageReports` of its own execution. See [Using the Maven plugin](javascript.md#using-the-maven-plugin).
