package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.FixedResult;
import tech.konnek.fastcrap.GoldenFile;
import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.internal.html.HtmlReportFile;
import tech.konnek.fastcrap.modules.scoring.CoverageKind;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HtmlReportFileTest {

    private final Reports reports =
            new FileReports(new ConsoleSummary("dev"), new HtmlReportFile(), new InMemoryReportFile(),
                    new InMemoryReportFile());

    @Test
    void a_method_name_is_escaped_and_the_file_is_utf_8(@TempDir Path dir) throws IOException {
        final Path file = dir.resolve("index.html");
        final ScoringResult result = new ScoringResult(
                List.of(FixedResult.score("com.example.A#m(List<Map<String, \u00E4>> & x)", 1, 1.0, 1.0, false)),
                new Summary(1, 0, 1.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION), List.of());

        reports.write(result, new ReportFiles("shop", List.of(),
                Optional.of(file), Optional.empty(), Optional.empty()));

        assertTrue(Files.readString(file, StandardCharsets.UTF_8)
                .contains("<td>com.example.A#m(List&lt;Map&lt;String, \u00E4&gt;&gt; &amp; x)</td>"));
    }

    @Test
    void the_header_names_the_coverage_kind(@TempDir Path dir) throws IOException {
        final Path file = dir.resolve("index.html");

        reports.write(FixedResult.withCoverage(CoverageKind.BRANCH), new ReportFiles("shop", List.of(),
                Optional.of(file), Optional.empty(), Optional.empty()));

        assertTrue(Files.readString(file, StandardCharsets.UTF_8).contains("<p>coverage: branch - threshold 30.0</p>"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("locales")
    void the_mock_up_result_renders_the_golden_page(String label, Locale locale, @TempDir Path dir)
            throws IOException {
        final Path file = dir.resolve("index.html");
        final Locale before = Locale.getDefault();
        Locale.setDefault(locale);
        try {
            reports.write(FixedResult.MOCK_UP, new ReportFiles("shop", List.of(),
                    Optional.of(file), Optional.empty(), Optional.empty()));
        } finally {
            Locale.setDefault(before);
        }

        assertEquals(GoldenFile.read("expected.html"), Files.readString(file, StandardCharsets.UTF_8));
    }

    static Stream<Arguments> locales() {
        return Stream.of(Arguments.of("english", Locale.US), Arguments.of("German, with a decimal comma",
                Locale.GERMANY));
    }
}
