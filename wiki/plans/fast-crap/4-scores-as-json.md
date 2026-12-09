# Slice 4 -- Feed the scores to a dashboard as JSON

Part of [fast-crap](../fast-crap.md).

A CI pipeline uploads the scores of each build to a dashboard or a quality tracker, which reads
one JSON file instead of scraping HTML.

## The change

- This slice introduces the port if it is the second file format to land (after slice 3's HTML,
  before the other of slices 4 and 5): `interface ReportFile { void write(ScoringResult result,
  Path file) throws IOException; }` in `reports.internal`; `HtmlReportFile` moves to
  `reports.internal.html` and implements it; `ReportsFactory` builds the adapters and passes them
  into `FileReports`, since `internal` never names an adapter. Landing after the port exists, the
  slice only adds its adapter package.
- Adapter package `tech.konnek.fastcrap.modules.reports.internal.json`:

```java
final class JsonReportFile implements ReportFile {
    public void write(ScoringResult result, Path file) throws IOException;
}
```

- A small hand-written writer (no JSON library): strings escaped per RFC 8259 (quote, backslash,
  control characters as `\uXXXX`), numbers written with `Double.toString` except whole numbers,
  which keep one decimal (`30.0`). UTF-8, one trailing newline, two-space indentation.
- CLI flag `--json <file>`; plugin parameter `jsonReport`. Not written unless named.
- The shape, property names in snake_case, methods worst first:

```json
{
  "tool": "fast-crap",
  "version": "1.0.0",
  "coverage_kind": "instruction",
  "threshold": 30.0,
  "summary": {
    "methods": 412,
    "methods_above_threshold": 3,
    "percent_above_threshold": 0.7,
    "highest_crap": 156.0,
    "crap_load": 24.6
  },
  "methods": [
    {
      "class": "com.example.Order",
      "method": "price",
      "descriptor": "(Lcom/example/Cart;I)D",
      "display_name": "com.example.Order#price(Cart, int)",
      "complexity": 12,
      "coverage": 0.0,
      "crap": 156.0,
      "crap_load": 12.4,
      "above_threshold": true
    }
  ]
}
```

- `coverage` is the ratio 0..1; `coverage_kind` is `instruction`, `line` or `branch` (slice 8).
  `version` is the one the entry point passed to `ReportsFactory.reports(version, clock)`.

## The tests that prove it

- `JsonReportFileTest` -- a fixed `ScoringResult` renders exactly the golden file
  `src/test/resources/reports/expected.json`; a method display name containing `"`, `\` and a tab
  is escaped; the output parses with Jackson, a test-scope dependency only.
- `CommandRunTest` gains: `--json out/scores.json` writes the file; without the flag no JSON file
  appears.
- Invoker project `check-passes` gains `<jsonReport>` and asserts the file exists.

## How a human sees it working

```text
java -jar fast-crap-cli/target/fast-crap-cli-1.0.0-SNAPSHOT-all.jar \
  --classes fast-crap-cli/target/classes --exec fast-crap-cli/target/jacoco.exec \
  --threshold 6 --json target/reports/fast-crap/scores.json
jq '.summary, .methods[0]' target/reports/fast-crap/scores.json
```

`jq` prints the summary and the worst method. The pipeline's upload step now has a file it can
send to the dashboard.

## Depends on

Slice 1 for the `ReportFile` port and the CLI; the plugin parameter reuses slice 2's `CheckMojo`.
