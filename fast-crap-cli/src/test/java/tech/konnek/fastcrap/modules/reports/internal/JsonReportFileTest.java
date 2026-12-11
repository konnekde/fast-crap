package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.FixedResult;
import tech.konnek.fastcrap.GoldenFile;
import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.internal.json.JsonReportFile;
import tech.konnek.fastcrap.modules.scoring.CoverageKind;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonReportFileTest {

    private final Reports reports =
            new FileReports(new ConsoleSummary("1.0.0"), new InMemoryReportFile(), new JsonReportFile("1.0.0"),
                    new InMemoryReportFile());

    @Test
    void the_mock_up_result_renders_the_golden_file(@TempDir Path dir) throws IOException {
        final Path file = dir.resolve("scores.json");

        reports.write(FixedResult.MOCK_UP, new ReportFiles("shop", List.of(),
                Optional.empty(), Optional.of(file), Optional.empty()));

        assertEquals(GoldenFile.read("expected.json"), Files.readString(file, StandardCharsets.UTF_8));
    }

    @Test
    void the_coverage_kind_is_written_in_lower_case(@TempDir Path dir) throws IOException {
        final Path file = dir.resolve("scores.json");

        reports.write(FixedResult.withCoverage(CoverageKind.BRANCH), new ReportFiles("shop", List.of(),
                Optional.empty(), Optional.of(file), Optional.empty()));

        assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("\"coverage_kind\": \"branch\","));
    }

    @Test
    void the_file_parses_as_json(@TempDir Path dir) throws IOException {
        final Path file = dir.resolve("scores.json");

        reports.write(FixedResult.MOCK_UP, new ReportFiles("shop", List.of(),
                Optional.empty(), Optional.of(file), Optional.empty()));

        final JsonNode tree = new ObjectMapper().readTree(Files.readString(file, StandardCharsets.UTF_8));
        assertEquals("1.0.0", tree.at("/version").asText());
        assertEquals(5, tree.at("/methods").size());
        assertEquals("com.example.Order#price(Cart, int)", tree.at("/methods/0/display_name").asText());
        assertEquals(156.04, tree.at("/methods/0/crap").asDouble());
    }

    @Test
    void a_display_name_is_escaped_and_the_file_is_utf_8(@TempDir Path dir) throws IOException {
        final Path file = dir.resolve("scores.json");
        final ScoringResult result = new ScoringResult(
                List.of(FixedResult.score("com.example.A#m(\"q\" \\ \t \u00E4)", 1, 1.0, 1.0, false)),
                new Summary(1, 0, 1.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION), List.of());

        reports.write(result, new ReportFiles("shop", List.of(),
                Optional.empty(), Optional.of(file), Optional.empty()));

        assertTrue(Files.readString(file, StandardCharsets.UTF_8)
                .contains("\"display_name\": \"com.example.A#m(\\\"q\\\" \\\\ \\u0009 \u00E4)\""));
    }
}
