package tech.konnek.fastcrap.modules.reports;

import tech.konnek.fastcrap.FixedResult;
import tech.konnek.fastcrap.modules.scoring.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.nio.file.Path;
import java.time.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConsoleSummaryTest {

    private static final ReportFiles NO_FILES = new ReportFiles("shop", List.of(),
            Optional.empty(), Optional.empty(), Optional.empty());

    private final Reports reports =
            ReportsFactory.reports("dev", Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void nothing_above_the_threshold_ends_in_ok() {
        final ScoringResult result = new ScoringResult(List.of(),
                new Summary(412, 0, 24.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION), List.of());

        assertEquals(List.of(
                "fast-crap dev -- coverage: instruction, threshold: 30.0",
                "Scored 412 methods: 0 above the threshold (0.0%), highest 24.0, CRAP load 0.0",
                "OK: no method above the threshold 30.0"),
                reports.consoleLines(result, NO_FILES, RunMode.GATE));
    }

    private static final List<String> THREE_ABOVE_LINES = List.of(
            "fast-crap 1.0.0 -- coverage: instruction, threshold: 30.0",
            "Scored 412 methods: 3 above the threshold (0.7%), highest 156.0, CRAP load 24.6",
            "",
            "   CRAP   CC  COVERAGE  METHOD",
            "  156.0   12      0.0%  com.example.Order#price(Cart, int)",
            "   39.1    8     21.4%  com.example.Order#lambda$price$0(Item)",
            "   32.2    6     10.0%  com.example.Invoice#total()",
            "",
            "FAILED: 3 methods above the threshold 30.0");

    private final Reports released =
            ReportsFactory.reports("1.0.0", Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void methods_above_the_threshold_are_tabled_and_end_in_failed() {
        assertEquals(THREE_ABOVE_LINES, released.consoleLines(FixedResult.MOCK_UP, NO_FILES, RunMode.GATE));
    }

    @Test
    void report_only_ends_in_a_line_that_says_the_build_is_not_failed() {
        final List<String> expected = List.of(
                "fast-crap 1.0.0 -- coverage: instruction, threshold: 30.0",
                "Scored 412 methods: 3 above the threshold (0.7%), highest 156.0, CRAP load 24.6",
                "",
                "   CRAP   CC  COVERAGE  METHOD",
                "  156.0   12      0.0%  com.example.Order#price(Cart, int)",
                "   39.1    8     21.4%  com.example.Order#lambda$price$0(Item)",
                "   32.2    6     10.0%  com.example.Invoice#total()",
                "",
                "REPORT ONLY: 3 methods above the threshold 30.0; the build is not failed");

        assertEquals(expected, released.consoleLines(FixedResult.MOCK_UP, NO_FILES, RunMode.REPORT_ONLY));
    }

    @Test
    void report_only_with_nothing_above_the_threshold_still_ends_in_ok() {
        final ScoringResult result = new ScoringResult(List.of(),
                new Summary(412, 0, 24.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION), List.of());

        assertEquals("OK: no method above the threshold 30.0",
                reports.consoleLines(result, NO_FILES, RunMode.REPORT_ONLY).get(2));
    }

    private static final Path HTML_FILE = Path.of("target", "reports", "fast-crap", "index.html");

    private static final ReportFiles WITH_HTML = new ReportFiles("shop", List.of(),
            Optional.of(HTML_FILE), Optional.empty(), Optional.empty());

    @Test
    void the_html_file_is_named_before_the_failed_line() {
        final List<String> expected = List.of(
                "fast-crap 1.0.0 -- coverage: instruction, threshold: 30.0",
                "Scored 412 methods: 3 above the threshold (0.7%), highest 156.0, CRAP load 24.6",
                "",
                "   CRAP   CC  COVERAGE  METHOD",
                "  156.0   12      0.0%  com.example.Order#price(Cart, int)",
                "   39.1    8     21.4%  com.example.Order#lambda$price$0(Item)",
                "   32.2    6     10.0%  com.example.Invoice#total()",
                "",
                "HTML report: " + HTML_FILE,
                "FAILED: 3 methods above the threshold 30.0");

        assertEquals(expected, released.consoleLines(FixedResult.MOCK_UP, WITH_HTML, RunMode.GATE));
    }

    @Test
    void the_html_file_is_named_before_the_ok_line() {
        final ScoringResult result = new ScoringResult(List.of(),
                new Summary(412, 0, 24.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION), List.of());

        assertEquals(List.of(
                "fast-crap dev -- coverage: instruction, threshold: 30.0",
                "Scored 412 methods: 0 above the threshold (0.0%), highest 24.0, CRAP load 0.0",
                "HTML report: " + HTML_FILE,
                "OK: no method above the threshold 30.0"),
                reports.consoleLines(result, WITH_HTML, RunMode.GATE));
    }

    @Test
    void the_html_file_is_named_with_slashes() {
        final ReportFiles windows = new ReportFiles("shop", List.of(),
                Optional.of(Path.of("target\\reports\\fast-crap\\index.html")), Optional.empty(),
                Optional.empty());

        assertEquals("HTML report: target/reports/fast-crap/index.html",
                released.consoleLines(FixedResult.MOCK_UP, windows, RunMode.GATE).get(8));
    }

    @Test
    void the_header_names_the_coverage_kind() {
        assertEquals("fast-crap 1.0.0 -- coverage: branch, threshold: 30.0", released
                .consoleLines(FixedResult.withCoverage(CoverageKind.BRANCH), NO_FILES, RunMode.GATE).get(0));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "a newline|10|\\u000a", "an escape|27|\\u001b", "a delete|127|\\u007f", "a tab|9|\\u0009"})
    void a_control_character_in_a_method_name_is_shown_as_its_unicode_escape(String label, int character,
            String shown) {
        final ScoringResult result = new ScoringResult(
                List.of(FixedResult.score("com.example.X#m" + (char) character + "x()", 3, 0.0, 12.0, true)),
                new Summary(1, 1, 12.0, 12.0, 100.0, 6.0, CoverageKind.INSTRUCTION), List.of());

        assertEquals("   12.0    3      0.0%  com.example.X#m" + shown + "x()",
                released.consoleLines(result, NO_FILES, RunMode.GATE).get(4));
    }

    @Test
    void the_lines_do_not_depend_on_the_default_locale() {
        final Locale before = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try {
            assertEquals(THREE_ABOVE_LINES, released.consoleLines(FixedResult.MOCK_UP, NO_FILES, RunMode.GATE));
        } finally {
            Locale.setDefault(before);
        }
    }
}
