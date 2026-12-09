# Slice 3 -- Browse every score in an HTML page

Part of [fast-crap](../fast-crap.md).

A developer who wants more than the methods above the threshold opens one HTML page, sorts all
scored methods by CRAP, complexity or coverage, and filters by name to find, say, every method of
`Order`.

## The change

- In `tech.konnek.fastcrap.modules.reports.internal`, no port yet (one implementation; the second
  file format to land turns it into the `ReportFile` port, slice 4 or 5):

```java
final class HtmlReportFile {
    void write(ScoringResult result, Path file) throws IOException;
}
```

- One self-contained file: inline CSS and a short inline script for sorting and filtering, no
  external assets, every text HTML-escaped. Columns CRAP, CC, Coverage, Method; rows worst first;
  rows above the threshold get class `above` (red). Header: coverage kind, threshold, the summary
  figures. Parent directories created, an existing file replaced.
- `FileReports` holds an `HtmlReportFile` and calls it when `ReportFiles.html()` is present.
  `ConsoleSummary` adds `HTML report: <path>` from the same `ReportFiles`.
- HTML is written by default in both front ends:
  - CLI: `--html <file>`, default `target/reports/fast-crap/index.html` relative to the working
    directory. The console ends with `HTML report: <path>` before the `OK`/`FAILED` line.
  - Plugin: parameter `htmlReport`, default
    `${project.build.directory}/reports/fast-crap/index.html`, same console line.
- Mock-up:

```text
+--------------------------------------------------------------------------+
| fast-crap report                       coverage: instruction  threshold 30 |
| 412 methods - 3 above threshold (0.7%) - highest 156.0 - CRAP load 24.6  |
| Filter: [ order______ ]                                                  |
+--------+------+----------+-----------------------------------------------+
| CRAP v | CC   | Coverage | Method                                        |
+--------+------+----------+-----------------------------------------------+
| 156.0  | 12   |   0.0%   | com.example.Order#price(Cart, int)        [red]|
|  39.1  |  8   |  21.4%   | com.example.Order#lambda$price$0(Item)    [red]|
|   2.0  |  2   | 100.0%   | com.example.Cart#add(Item)                    |
+--------+------+----------+-----------------------------------------------+
  Click a column header to sort; click again to reverse. Rows above the
  threshold are red. The filter hides rows whose method does not contain
  the typed text (case ignored).
```

## The tests that prove it

- `HtmlReportFileTest` -- a fixed `ScoringResult` renders exactly the golden file
  `src/test/resources/reports/expected.html`; a method name containing `<`, `>` and `&` comes out
  escaped; writing into a missing directory creates it.
- `CommandRunTest` gains: no `--html` -> `target/reports/fast-crap/index.html` exists under the
  working directory and the console names it; `--html out/x.html` -> that file.
- Invoker project `check-fails` gains: `target/reports/fast-crap/index.html` exists and contains
  the failing method.

## How a human sees it working

```text
java -jar fast-crap-cli/target/fast-crap-cli-1.0.0-SNAPSHOT-all.jar \
  --classes fast-crap-cli/target/classes --exec fast-crap-cli/target/jacoco.exec --threshold 6
xdg-open target/reports/fast-crap/index.html
```

The browser shows every scored method; clicking "Coverage" puts the least covered first; typing
`Crap` in the filter leaves only the methods of classes and methods with that name. The developer
picks the next method to test from the page.

## Depends on

Slice 1 for the CLI and the `reports` module. The plugin default reuses slice 2's `CheckMojo`;
shipped without slice 2, the CLI half stands alone.
