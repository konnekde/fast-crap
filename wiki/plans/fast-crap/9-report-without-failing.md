# Slice 9 -- See the scores on every build without failing it

Part of [fast-crap](../fast-crap.md).

A team not ready to gate on CRAP yet still wants the scores of every build in its log and as a
page, so the numbers are visible before anyone enforces them.

## The change

- New goal `report` in `tech.konnek.fastcrap.modules.maven.internal`:

```java
@Mojo(name = "report", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true)
public class ReportMojo extends AbstractMavenReport {
    public String getOutputName();                    // "fast-crap/index"
    public String getName(Locale locale);             // "fast-crap"
    public String getDescription(Locale locale);      // "CRAP scores of every method"
    public boolean isExternalReport();                // true: fast-crap writes its own HTML
    public boolean canGenerateReport();               // false for pom packaging or no .class files
    protected void executeReport(Locale locale) throws MavenReportException;
}
```

- Dependency `org.apache.maven.reporting:maven-reporting-impl` 4.0.0. A Maven report cannot
  extend `CheckMojo`'s base, so `ReportMojo` declares every `check` parameter again (`threshold`,
  `classesDirectories`, `execFiles`, `missingCoverage`, and from their slices `jsonReport`,
  `xmlReport`, `includes`, `excludes`, `coverage`) and shares `PluginRun`. It has no `htmlReport`:
  the HTML page always goes to `<report output directory>/fast-crap/index.html`, which run on its
  own is `target/reports/fast-crap/index.html` (the `outputDirectory` default of
  `maven-reporting-impl` 4, `${project.build.directory}/reports`) -- where `check` writes it too.
- The threshold stays required: it decides which rows are red and what the summary counts.
- `RunMode.REPORT_ONLY`: `ConsoleSummary` ends with
  `REPORT ONLY: 3 methods above the threshold 30.0; the build is not failed` instead of the
  `FAILED` line. `ReportMojo` never throws `MojoFailureException`; input errors still end the build
  with their message, as `MavenReportException`.
- `executeReport` calls the factories (it is the entry point), `PluginRun.score`, then
  `Reports.consoleLines(result, files, REPORT_ONLY)` to the log and `Reports.write`.
- README: a "Report only" section with `mvn verify fast-crap:report`.

## The tests that prove it

- `ReportMojoTest` -- `canGenerateReport` is false for pom packaging and for a classes directory
  without `.class` files, true otherwise.
- `ConsoleSummaryTest` gains the `REPORT ONLY` ending.
- Invoker project `report-standalone` -- the failing method of `check-fails`, run with
  `fast-crap:report` -> `BUILD SUCCESS`, the `REPORT ONLY` line in the log,
  `target/reports/fast-crap/index.html` exists and lists the method in red.
- Invoker project `report-input-error` -- a stale exec -> build error with the stale message.

## How a human sees it working

```text
mvn -B install
cd fast-crap-maven-plugin/src/it/report-standalone
mvn verify tech.konnek.fast-crap:fast-crap-maven-plugin:1.0.0-SNAPSHOT:report
xdg-open target/reports/fast-crap/index.html
```

The log shows the summary and `REPORT ONLY: 1 methods above the threshold 30.0; the build is not
failed`, then `BUILD SUCCESS`; the page lists the method in red. The team watches its scores
before deciding to gate on them.

## Depends on

Slice 2 for `PluginRun` and the parameters, slice 3 for the HTML page it writes.
