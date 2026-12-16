package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.GoldenFile;
import tech.konnek.fastcrap.modules.reports.*;
import tech.konnek.fastcrap.modules.reports.internal.xml.Crap4jXmlReportFile;
import tech.konnek.fastcrap.modules.scoring.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.stream.Stream;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.jupiter.api.Assertions.assertEquals;

class Crap4jXmlReportFileTest {

    private static final Clock KATHMANDU =
            Clock.fixed(Instant.parse("2026-12-08T08:18:11Z"), ZoneId.of("Asia/Kathmandu"));

    private static final ScoringResult MOCK_UP_WITH_IDS = new ScoringResult(List.of(
            score("com.example.Order", "price", "(Lcom/example/Cart;I)D", "price(Cart, int)", 12, 0.0, 156.04, 12.4),
            score("com.example.Order", "lambda$price$0", "(Lcom/example/Item;)D", "lambda$price$0(Item)", 8,
                    0.2142857, 39.0768, 6.55),
            score("com.example.Invoice", "total", "()D", "total()", 6, 0.1, 32.2, 5.6),
            score("com.example.Invoice", "id", "()I", "id()", 2, 1.0, 2.0, 0.0),
            score("com.example.Order", "<init>", "(Lcom/example/Cart;)V", "<init>(Cart)", 1, 1.0, 1.0, 0.0)),
            new Summary(5, 3, 156.04, 24.55, 60.0, 30.0, CoverageKind.INSTRUCTION), List.of());

    private static final List<String> LEFT_OUT = List.of("/crap_result/testClassDirectories",
            "/crap_result/sourceDirectories", "/crap_result/libClasspaths", "/crap_result/stats/global",
            "/crap_result/stats/shareStatsUrl");

    private final Reports reports = new FileReports(new ConsoleSummary("dev"), new InMemoryReportFile(),
            new InMemoryReportFile(), new Crap4jXmlReportFile(KATHMANDU));

    private static MethodScore score(String className, String methodName, String descriptor, String signature,
            int complexity, double coverage, double crap, double crapLoad) {
        final MethodId id = new MethodId(className, methodName, descriptor, className + "#" + signature, "");
        return new MethodScore(id, complexity, coverage, crap, crapLoad, crapLoad > 0);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("locales")
    void the_result_renders_the_golden_file(String label, Locale locale, @TempDir Path dir) throws IOException {
        final Path file = dir.resolve("report.xml");
        final Locale before = Locale.getDefault();
        Locale.setDefault(locale);
        try {
            reports.write(MOCK_UP_WITH_IDS, xmlTo(file));
        } finally {
            Locale.setDefault(before);
        }

        assertEquals(GoldenFile.read("expected-crap4j.xml"), Files.readString(file, StandardCharsets.UTF_8));
    }

    /**
     * crap4j-sample.xml is written from the element order of crap4j's own writer ({@code SystemCrapStats.toXml},
     * {@code CrapProject.toXml} in github.com/ZsoltFabok/org.crap4j, EPL-1.0). It is cross-checked against the
     * real report {@code CrapReport.xml} in github.com/mrdavidlaing/crap4net-with-hudson-crap4j; no file of either
     * is copied.
     */
    @Test
    void the_elements_and_their_nesting_are_those_of_a_crap4j_report_but_for_the_ones_left_out(@TempDir Path dir)
            throws Exception {
        final Path file = dir.resolve("report.xml");

        reports.write(MOCK_UP_WITH_IDS, xmlTo(file));

        assertEquals(
                elementPaths(GoldenFile.read("crap4j-sample.xml")).stream()
                        .filter(path -> LEFT_OUT.stream().noneMatch(path::startsWith)).toList(),
                elementPaths(Files.readString(file, StandardCharsets.UTF_8)));
    }

    @Test
    void a_class_location_is_written_with_slashes(@TempDir Path dir) throws Exception {
        final Path file = dir.resolve("report.xml");
        final ReportFiles files = new ReportFiles("shop", List.of(Path.of("build\\clover.xml")),
                Optional.empty(), Optional.empty(), Optional.of(file));

        reports.write(MOCK_UP_WITH_IDS, files);

        final Element location = (Element) DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(file.toFile()).getElementsByTagName("classDirectory").item(0);
        assertEquals("build/clover.xml", location.getTextContent());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("javascriptRows")
    void a_javascript_row_has_its_file_as_package_and_the_rest_as_class(String label, MethodId id,
            String packageName, String className, String fullMethod, @TempDir Path dir) throws Exception {
        final Path file = dir.resolve("report.xml");
        final ScoringResult result = new ScoringResult(List.of(new MethodScore(id, 3, 1.0, 3.0, 0.0, false)),
                new Summary(1, 0, 3.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION), List.of());

        reports.write(result, xmlTo(file));

        final Element method = (Element) DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(file.toFile()).getElementsByTagName("method").item(0);
        assertEquals(List.of(packageName, className, fullMethod),
                List.of("package", "className", "fullMethod").stream()
                        .map(tag -> method.getElementsByTagName(tag).item(0).getTextContent()).toList());
    }

    static Stream<Arguments> javascriptRows() {
        return Stream.of(
                Arguments.of("a method",
                        new MethodId("src/cart.js#Cart", "total", "", "src/cart.js#Cart.total", "src/cart.js"),
                        "src/cart.js", "Cart", "Cart.total"),
                Arguments.of("a file-level function",
                        new MethodId("src/cart.js", "clamp", "", "src/cart.js#clamp", "src/cart.js"),
                        "src/cart.js", "", "clamp"),
                Arguments.of("a # in the path",
                        new MethodId("C#/cart.js#Cart", "total", "", "C#/cart.js#Cart.total", "C#/cart.js"),
                        "C#/cart.js", "Cart", "Cart.total"),
                Arguments.of("a private method",
                        new MethodId("src/cart.js#Cart", "#x", "", "src/cart.js#Cart.#x", "src/cart.js"),
                        "src/cart.js", "Cart", "Cart.#x"),
                Arguments.of("a not-parsed row with a # in its path",
                        new MethodId("C#/old.js", "(not parsed)", "", "C#/old.js (not parsed)", "C#/old.js"),
                        "C#/old.js", "", "(not parsed)"));
    }

    private static ReportFiles xmlTo(Path file) {
        return new ReportFiles("shop", List.of(Path.of("target/classes"), Path.of("lib/order.jar")),
                Optional.empty(), Optional.empty(), Optional.of(file));
    }

    private static List<String> elementPaths(String xml) throws Exception {
        final Document document = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new InputSource(new StringReader(xml)));
        final List<String> paths = new ArrayList<>();
        collect(document.getDocumentElement(), "", paths);
        return paths.stream().distinct().toList();
    }

    private static void collect(Element element, String parent, List<String> paths) {
        final String path = parent + "/" + element.getTagName();
        paths.add(path);
        for (Node child = element.getFirstChild(); child != null; child = child.getNextSibling()) {
            if (child instanceof Element nested) {
                collect(nested, path, paths);
            }
        }
    }

    static Stream<Arguments> locales() {
        return Stream.of(Arguments.of("english", Locale.US), Arguments.of("German, with a decimal comma",
                Locale.GERMANY));
    }
}
