package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.FixedResult;
import tech.konnek.fastcrap.modules.reports.*;
import tech.konnek.fastcrap.modules.reports.internal.html.*;
import tech.konnek.fastcrap.modules.scoring.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.xml.sax.InputSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.jupiter.api.Assertions.*;

class FileReportsTest {

    private final InMemoryReportFile jsonFile = new InMemoryReportFile();

    private final Reports reports = new FileReports(new ConsoleSummary("dev"), new HtmlReportFile(), jsonFile,
            new InMemoryReportFile());

    private static ReportFiles htmlAt(Path file) {
        return new ReportFiles("shop", List.of(), Optional.of(file), Optional.empty(), Optional.empty());
    }

    @Test
    void the_json_file_is_not_written_unless_named(@TempDir Path dir) throws IOException {
        reports.write(FixedResult.MOCK_UP, htmlAt(dir.resolve("index.html")));

        assertEquals(List.of(), jsonFile.written());
    }

    @Test
    void the_json_file_is_written_when_named(@TempDir Path dir) throws IOException {
        final Path file = dir.resolve("scores.json");

        reports.write(FixedResult.MOCK_UP, new ReportFiles("shop", List.of(),
                Optional.empty(), Optional.of(file), Optional.empty()));

        assertEquals(List.of(file), jsonFile.written());
    }

    @Test
    void a_missing_directory_is_created(@TempDir Path dir) throws IOException {
        final Path file = dir.resolve("target").resolve("reports").resolve("index.html");

        reports.write(FixedResult.MOCK_UP, htmlAt(file));

        assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("com.example.Order#price(Cart, int)"));
    }

    private static final Path WORKING_DIRECTORY_REPORT = Path.of("fast-crap-file-reports-test.html");

    @AfterEach
    void removeTheReportInTheWorkingDirectory() throws IOException {
        Files.deleteIfExists(WORKING_DIRECTORY_REPORT);
    }

    @Test
    void a_file_in_the_working_directory_needs_no_directory() throws IOException {
        reports.write(FixedResult.MOCK_UP, htmlAt(WORKING_DIRECTORY_REPORT));

        assertTrue(Files.exists(WORKING_DIRECTORY_REPORT));
    }

    @Test
    void an_existing_longer_file_is_replaced_by_exactly_the_new_content(@TempDir Path dir) throws IOException {
        final Path file = dir.resolve("index.html");
        reports.write(FixedResult.MOCK_UP, htmlAt(file));
        final String content = Files.readString(file, StandardCharsets.UTF_8);
        Files.writeString(file, content + content, StandardCharsets.UTF_8);

        reports.write(FixedResult.MOCK_UP, htmlAt(file));

        assertEquals(content, Files.readString(file, StandardCharsets.UTF_8));
    }

    @Test
    void the_file_system_root_is_refused_as_a_report_file() {
        final Path root = Path.of("/").toAbsolutePath().getRoot();

        final ReportNotWritten thrown =
                assertThrows(ReportNotWritten.class, () -> reports.write(FixedResult.MOCK_UP, htmlAt(root)));

        assertTrue(thrown.getMessage().startsWith("fast-crap: cannot write " + root + " ("), thrown.getMessage());
    }

    @Test
    void a_file_that_cannot_be_written_is_named_with_its_reason(@TempDir Path dir) throws IOException {
        final Path blocker = Files.writeString(dir.resolve("blocker"), "a file, not a directory");
        final Path file = blocker.resolve("index.html");

        final ReportNotWritten thrown =
                assertThrows(ReportNotWritten.class, () -> reports.write(FixedResult.MOCK_UP, htmlAt(file)));

        assertTrue(thrown.getMessage().startsWith("fast-crap: cannot write " + file + " ("), thrown.getMessage());
    }

    @Test
    void a_file_that_cannot_be_written_is_named_with_slashes(@TempDir Path dir) throws IOException {
        final Path blocker = Files.writeString(dir.resolve("blocker"), "a file, not a directory");
        final Path file = blocker.resolve("reports\\index.html");

        final ReportNotWritten thrown =
                assertThrows(ReportNotWritten.class, () -> reports.write(FixedResult.MOCK_UP, htmlAt(file)));

        assertTrue(thrown.getMessage().startsWith("fast-crap: cannot write %s/reports/index.html (".formatted(blocker)),
                thrown.getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "a control character|1", "a lone high surrogate|55296", "a lone low surrogate|56320",
        "the non-character U+FFFE|65534"})
    void every_report_is_valid_for_a_method_name_that_xml_or_utf_8_cannot_hold(String label, int character,
            @TempDir Path dir) throws Exception {
        final String name = "m" + (char) character + "x";
        final MethodId id = new MethodId("com.example.X", name, "()V", "com.example.X#" + name + "()", "");
        final ScoringResult result = new ScoringResult(List.of(new MethodScore(id, 3, 0.0, 12.0, 6.0, true)),
                new Summary(1, 1, 12.0, 6.0, 100.0, 6.0, CoverageKind.INSTRUCTION), List.of());
        final ReportFiles files = new ReportFiles("shop", List.of(), Optional.of(dir.resolve("index.html")),
                Optional.of(dir.resolve("scores.json")), Optional.of(dir.resolve("report.xml")));

        ReportsFactory.reports("dev", Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC))
                .write(result, files);

        final String replaced = "m\uFFFDx";
        assertTrue(Files.readString(dir.resolve("index.html"), StandardCharsets.UTF_8)
                .contains("<td>com.example.X#" + replaced + "()</td>"));
        assertEquals(replaced, new ObjectMapper().readTree(dir.resolve("scores.json").toFile())
                .at("/methods/0/method").asText());
        assertEquals(replaced, DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(new InputSource(Files.newBufferedReader(dir.resolve("report.xml"))))
                .getElementsByTagName("methodName").item(0).getTextContent());
    }
}
