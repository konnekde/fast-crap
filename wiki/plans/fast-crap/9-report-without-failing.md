# Slice 9 -- See the scores on every build without failing it, also on the Maven site

Part of [fast-crap](../fast-crap.md).

A team not ready to gate on CRAP yet still wants the scores of every build, and wants them on the
project's Maven site beside the other reports, so the numbers are visible before anyone enforces
them.

## The change

- New goal `report` in `tech.konnek.fastcrap.modules.maven.internal`:

```java
@Mojo(name = "report", defaultPhase = LifecyclePhase.VERIFY, threadSafe = true)
public class ReportMojo extends AbstractMavenReport {
    public String getOutputName();                    // "fast-crap/index"
    public String getName(Locale locale);             // "fast-crap"
    public String getDescription(Locale locale);      // "CRAP scores of every method"
    public boolean isExternalReport();                // true: fast-crap writes its own HTML
    public boolean canGenerateReport();               // false for pom packaging or skip
    protected void executeReport(Locale locale) throws MavenReportException;
}
```

- Dependency `org.apache.maven.reporting:maven-reporting-impl` 4.0.0.
- Same parameters as `check` (threshold still required: it decides which rows are red), sharing
  `PluginRun`; it never throws `MojoFailureException`. Input errors still end the build with the
  message, as `MavenReportException`.
- Standalone (`mvn verify fast-crap:report`): writes the HTML page to the report output directory,
  `target/reports/fast-crap/index.html` -- the same place `check` writes it -- plus the JSON and
  XML files when configured, and logs the console summary ending in
  `fast-crap: 3 methods above the CRAP threshold 30.0 (report only, build not failed)`.
- In `mvn site` (listed under `<reporting>`): the site's "Project Reports" menu gets an entry
  "fast-crap" linking to `fast-crap/index.html` inside the site.
- The HTML page is slice 3's `HtmlReportFile`; nothing new is rendered.
- README: a "Report only / Maven site" section with the `<reporting>` snippet.

## The tests that prove it

- Invoker project `report-standalone` -- the failing method of `check-fails`, run with
  `fast-crap:report` -> `BUILD SUCCESS`, the "report only" line in the log,
  `target/reports/fast-crap/index.html` exists.
- Invoker project `report-site` -- `mvn site` with the goal under `<reporting>` ->
  `target/site/fast-crap/index.html` exists and `target/site/project-reports.html` links to it.
- Invoker project `report-input-error` -- a stale exec -> build error with the stale message.
- `PluginRunTest` gains: `canGenerateReport` is false for pom packaging and for `skip`.

## How a human sees it working

```text
mvn -B install
cd fast-crap-maven-plugin/src/it/report-site
mvn site
xdg-open target/site/project-reports.html
```

The project's site shows "fast-crap" under Project Reports; clicking it opens the sortable page
with the method above the threshold in red, and the build said `BUILD SUCCESS`. The team watches
its scores before deciding to gate on them.

## Depends on

Slice 2 for `PluginRun` and the parameters, slice 3 for the HTML page it publishes.
