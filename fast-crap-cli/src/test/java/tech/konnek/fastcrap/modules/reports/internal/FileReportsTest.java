package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.FixedResult;
import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.ReportNotWritten;
import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.internal.html.HtmlReportFile;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void a_file_in_the_working_directory_needs_no_directory() throws IOException {
        final Path file = Path.of("fast-crap-file-reports-test.html");
        try {
            reports.write(FixedResult.MOCK_UP, htmlAt(file));

            assertTrue(Files.exists(file));
        } finally {
            Files.deleteIfExists(file);
        }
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
}
