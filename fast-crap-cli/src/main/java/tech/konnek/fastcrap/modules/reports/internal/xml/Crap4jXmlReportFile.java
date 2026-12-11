package tech.konnek.fastcrap.modules.reports.internal.xml;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.internal.ReportFile;
import tech.konnek.fastcrap.modules.scoring.MethodScore;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;

public final class Crap4jXmlReportFile implements ReportFile {

    // 12/8/26 2:03 PM
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("M/d/yy h:mm a", Locale.US);

    private static final String CRAP = "crap";

    private static final String CRAP_LOAD = "crapLoad";

    private static final double PERCENT = 100.0;

    private static final double TALLEST_BAR = 170.0;

    private static final double SHORTEST_BAR = 28.0;

    private final Clock clock;

    public Crap4jXmlReportFile(Clock clock) {
        this.clock = clock;
    }

    @Override
    public void save(ScoringResult result, ReportFiles files, Path file) throws IOException {
        try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            final IndentedXml xml = new IndentedXml(XMLOutputFactory.newInstance().createXMLStreamWriter(writer));
            xml.begin();
            document(xml, result, files);
            xml.end();
        } catch (XMLStreamException e) {
            throw new IOException(e);
        }
    }

    private void document(IndentedXml xml, ScoringResult result, ReportFiles files) throws XMLStreamException {
        xml.open("crap_result");
        xml.leaf("project", files.projectName());
        xml.leaf("project_id", Long.toString(clock.millis()));
        xml.leaf("timestamp", TIMESTAMP.format(LocalDateTime.now(clock)));
        xml.open("classDirectories");
        for (final Path location : files.classLocations()) {
            xml.leaf("classDirectory", location.toString());
        }
        xml.close();
        stats(xml, result);
        xml.open("methods");
        for (final MethodScore score : result.scores()) {
            method(xml, score);
        }
        xml.close();
        xml.close();
    }

    private static void stats(IndentedXml xml, ScoringResult result) throws XMLStreamException {
        final Summary summary = result.summary();
        final Crap4jStats stats = Crap4jStats.of(result.scores());
        xml.open("stats");
        xml.leaf("name", "Method Crap Stats");
        xml.leaf("totalCrap", decimals(stats.totalCrap()));
        xml.leaf(CRAP, decimals(stats.average()));
        xml.leaf("median", decimals(stats.median()));
        xml.leaf("average", decimals(stats.average()));
        xml.leaf("stdDev", decimals(stats.stdDev()));
        xml.leaf("methodCount", Integer.toString(summary.methods()));
        xml.leaf("crapMethodCount", Integer.toString(summary.aboveThreshold()));
        xml.leaf("crapMethodPercent", decimals(summary.percentAboveThreshold()));
        xml.leaf(CRAP_LOAD, whole(summary.crapLoad()));
        xml.leaf("crapThreshold", BigDecimal.valueOf(summary.threshold()).stripTrailingZeros().toPlainString());
        histogram(xml, stats.histogram());
        xml.close();
    }

    private static void histogram(IndentedXml xml, Map<Bucket, Integer> counts) throws XMLStreamException {
        final int largest = Collections.max(counts.values());
        xml.open("histogram");
        for (final Map.Entry<Bucket, Integer> entry : counts.entrySet()) {
            xml.open("hist");
            xml.leaf("place", entry.getKey().place());
            xml.leaf("value", Integer.toString(entry.getValue()));
            xml.leaf("height", decimals(height(entry.getValue(), largest)) + "px");
            xml.close();
        }
        xml.close();
    }

    private static double height(int count, int largest) {
        if (count == 0) {
            return 0.0;
        }
        return Math.max(count * TALLEST_BAR / largest, SHORTEST_BAR);
    }

    private static void method(IndentedXml xml, MethodScore score) throws XMLStreamException {
        final String className = score.id().className();
        final String displayName = score.id().displayName();
        xml.open("method");
        final int split = className.indexOf('\\') >= 0 ? className.lastIndexOf('\\') : className.lastIndexOf('.');
        xml.leaf("package", className.substring(0, Math.max(split, 0)));
        xml.leaf("className", className.substring(split + 1));
        xml.leaf("methodName", score.id().methodName());
        xml.leaf("methodSignature", score.id().descriptor());
        xml.leaf("fullMethod", displayName.substring(displayName.indexOf('#') + 1));
        xml.leaf(CRAP, decimals(score.crap()));
        xml.leaf("complexity", Integer.toString(score.complexity()));
        xml.leaf("coverage", decimals(score.coverage() * PERCENT));
        xml.leaf(CRAP_LOAD, whole(score.crapLoad()));
        xml.close();
    }

    private static String decimals(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    private static String whole(double value) {
        return Long.toString(Math.round(value));
    }
}
