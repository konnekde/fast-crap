# Slice 5 -- Feed the scores to tools that read crap4j results

Part of [fast-crap](../fast-crap.md).

A team whose CI server already shows crap4j results (for example through a crap4j plugin of their
CI server) points that tool at fast-crap's XML file and keeps its charts, now for Java 21+ code.

## The change

- This slice introduces the port if it is the second file format to land (after slice 3's HTML,
  before the other of slices 4 and 5): `interface ReportFile { void write(ScoringResult result,
  Path file) throws IOException; }` in `reports.internal`; `HtmlReportFile` moves to
  `reports.internal.html` and implements it; `ReportsFactory` builds the adapters and passes them
  into `FileReports`, since `internal` never names an adapter. Landing after the port exists, the
  slice only adds its adapter package.
- Adapter package `tech.konnek.fastcrap.modules.reports.internal.xml`:

```java
final class Crap4jXmlReportFile implements ReportFile {
    public void write(ScoringResult result, Path file) throws IOException;   // JDK XMLStreamWriter
}
```

- CLI flag `--xml <file>`; plugin parameter `xmlReport`. Not written unless named.
- The shape is crap4j's `report.xml`. First step of the slice: take a real crap4j `report.xml`
  (the test resources of the open-source crap4j plugin for Jenkins carry several) into
  `src/test/resources/reports/crap4j-sample.xml` and match element names, order and number
  formats to it. The expected shape, to be confirmed against that sample:

```xml
<crap_result>
  <project>fast-crap</project>
  <timestamp>2026-12-08 14:03:11</timestamp>
  <stats>
    <name>Method Crap Stats</name>
    <totalCrap>1234.5</totalCrap>
    <crap>2.99</crap>
    <median>1.0</median>
    <average>2.99</average>
    <stdDev>8.1</stdDev>
    <methodCount>412</methodCount>
    <crapMethodCount>3</crapMethodCount>
    <crapMethodPercent>0.73</crapMethodPercent>
    <crapLoad>24.6</crapLoad>
    <crapThreshold>30.0</crapThreshold>
  </stats>
  <methods>
    <method>
      <package>com.example</package>
      <className>Order</className>
      <methodName>price</methodName>
      <methodSignature>(Lcom/example/Cart;I)D</methodSignature>
      <fullMethod>double price(com.example.Cart, int)</fullMethod>
      <crap>156.0</crap>
      <complexity>12</complexity>
      <coverage>0.0</coverage>
      <crapLoad>12.4</crapLoad>
    </method>
  </methods>
</crap_result>
```

- `coverage` here is a percentage 0..100, as crap4j writes it. `project` is
  `ReportFiles.projectName` (the CLI's working directory name, the Maven `artifactId`);
  `timestamp` comes from the `Clock` given to `ReportsFactory`, so golden tests fix it. If the sample shows elements fast-crap cannot fill
  (crap4j's histogram, global averages across projects), they are left out, and the slice records
  which ones in the README.

## The tests that prove it

- `Crap4jXmlReportFileTest` -- a fixed `ScoringResult` renders the golden file
  `src/test/resources/reports/expected-crap4j.xml`; every element name and its nesting in the
  output also occurs in `crap4j-sample.xml` (a structural comparison, values ignored).
- `CommandRunTest` gains `--xml out/report.xml`.
- Invoker project `check-passes` gains `<xmlReport>` and asserts the file exists.

## How a human sees it working

```text
java -jar fast-crap-cli/target/fast-crap-cli-1.0.0-SNAPSHOT-all.jar \
  --classes fast-crap-cli/target/classes --exec fast-crap-cli/target/jacoco.exec \
  --threshold 6 --xml target/reports/fast-crap/report.xml
```

The file opens in any XML viewer with the `crap_result` structure; pointed at it, a CI plugin that
reads crap4j reports shows the method table and the CRAP figures for the build.

## Depends on

Slice 1 for the `ReportFile` port and the CLI; the plugin parameter reuses slice 2's `CheckMojo`.
