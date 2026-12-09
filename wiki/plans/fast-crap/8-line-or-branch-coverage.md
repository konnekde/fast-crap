# Slice 8 -- Score by line or branch coverage instead

Part of [fast-crap](../fast-crap.md).

A team whose coverage rules are written in lines, or in branches, scores CRAP with the same
measure, so a method that "has coverage" by their standard also scores as covered.

## The change

- `CoverageKind` gains `LINE` and `BRANCH`. CLI: `--coverage instruction|line|branch` (default
  `instruction`, case ignored, anything else -> usage error). Plugin: `coverage` (a String),
  user property `fastcrap.coverage`, default `instruction`, parsed ignoring case by `PluginRun`;
  an unknown value is the build error `fast-crap: coverage must be instruction, line or branch, got 'lines'`.
- `Coverage.ratio(String className, IMethodCoverage method, CoverageKind kind, boolean classLoaded)`.
  A method JaCoCo does not measure keeps slice 1's rule for every kind (1.0 if its class was
  loaded, else 0.0). For measured methods:

| Kind | Ratio | When the method has none |
|---|---|---|
| `INSTRUCTION` | covered instructions / instructions | cannot happen for a measured method |
| `LINE` | covered lines / lines; a partly covered line counts as covered (JaCoCo's line counter) | the class has instructions but no line numbers -> input error naming `className` |
| `BRANCH` | covered branches / branches | no branches: 1.0 if the method ran at all (any instruction covered), else 0.0 |

- New input error (exit 2 / build error), raised for the first class without line numbers:
  `fast-crap: com/example/Order.class was compiled without line numbers; use --coverage instruction or compile with -g`.
- Every report already carries the coverage kind (console header, HTML header, JSON
  `coverage_kind`); the crap4j XML has no such element and stays as it is.

## The tests that prove it

- `CoverageKindTest` -- one fixture method with 4 lines, 2 branches, one branch run: the
  instruction ratio equals JaCoCo's instruction counter, the line ratio JaCoCo's line counter, the
  branch ratio 0.5. A branch-free method run once -> branch 1.0; never run -> 0.0.
- `InvalidInputTest` gains: `--coverage line` on a fixture compiled with `-g:none`.
- `CommandRunTest` gains: `--coverage BRANCH` accepted; `--coverage lines` prints usage and exits 2.
- `ConsoleSummaryTest` gains the header `coverage: branch`.
- Invoker project `branch-coverage` -- `-Dfastcrap.coverage=branch` on a project whose one
  method has an untested branch: its score in the log is computed from branch coverage 0.5.

## How a human sees it working

```text
java -jar fast-crap-cli/target/fast-crap-cli-1.0.0-SNAPSHOT-all.jar \
  --classes fast-crap-cli/target/classes --exec fast-crap-cli/target/jacoco.exec \
  --threshold 6 --coverage branch
```

The header reads `coverage: branch`, and methods with an untested branch score higher than with
instruction coverage. The team's CRAP gate now speaks the same coverage language as their other
rules.

## Depends on

Slice 1 for scoring and the console summary; the plugin parameter reuses slice 2's `CheckMojo`.
