package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.method;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.stmt;

class CloverReportTest {

    private static final String PROLOG = "<?xml version=\"1.0\"?>";

    private static final String RUN = "App\\A::run";

    private static String cannotRead(Path report, String cause) {
        return "fast-crap: cannot read " + report + " (" + cause + ")";
    }

    private static InvalidInput refused(Path dir, String reportText) throws IOException {
        final PhpProject project = PhpProject.at(dir);
        final Locale before = Locale.getDefault();
        Locale.setDefault(Locale.ROOT);
        try {
            project.writeReport(reportText);
            return assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, project.report()));
        } finally {
            Locale.setDefault(before);
        }
    }

    @Test
    void one_method_coverage_is_read(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).score(30.0);

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void files_under_a_package_are_read_as_well(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cloverInPackage(PhpProject.THIN_CLOVER.toArray(String[]::new)).score(30.0);

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void an_iso_8859_1_source_is_decoded_leniently_beside_a_good_one(@TempDir Path dir) throws Exception {
        final byte[] latin = "<?php\nnamespace App;\nclass B { function run() { return \"\u00e9\"; } }\n"
                .getBytes(StandardCharsets.ISO_8859_1);

        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new))
                .file("src/B.php", latin).clover(method(3, "run", 1), stmt(3, 1)).score(30.0);

        assertEquals(List.of("App\\A::run", "App\\B::run"),
                result.scores().stream().map(score -> score.id().displayName()).sorted().toList());
        assertEquals(List.of(), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lineEndings")
    void every_line_ending_gives_the_same_rows(String label, String prefix, String newline, @TempDir Path dir)
            throws Exception {
        final String source = prefix + """
                <?php
                namespace App;
                class A {
                    function first() { return 1; }
                    function second() { return 2; }
                }
                """.replace("\n", newline);

        final ScoringResult result = PhpProject.at(dir).file("src/A.php", source).clover(
                method(4, "first", 1), stmt(4, 1), method(5, "second", 0), stmt(5, 0)).score(30.0);

        assertEquals(1.0, ScoreRows.row(result, "App\\A::first").coverage());
        assertEquals(0.0, ScoreRows.row(result, "App\\A::second").coverage());
    }

    static Stream<Arguments> lineEndings() {
        return Stream.of(
                Arguments.of("LF", "", "\n"),
                Arguments.of("CRLF", "", "\r\n"),
                Arguments.of("a byte order mark and LF", "\uFEFF", "\n"),
                Arguments.of("a lone CR", "", "\r"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("malformedAttributes")
    void a_malformed_attribute_is_a_read_error_with_its_cause(String label, String lines, String cause,
            @TempDir Path dir) throws Exception {
        final String report = PROLOG + "<coverage><project><file name=\"" + dir.resolve("src/A.php") + "\">"
                + lines + "</file></project></coverage>";

        assertEquals(cannotRead(dir.resolve("build/clover.xml"), cause), refused(dir, report).getMessage());
    }

    static Stream<Arguments> malformedAttributes() {
        return Stream.of(
                Arguments.of("a line number that is not a number", "<line num=\"x\" type=\"stmt\" count=\"1\"/>",
                        "For input string: \"x\""),
                Arguments.of("a count that is not a number", "<line num=\"1\" type=\"stmt\" count=\"many\"/>",
                        "For input string: \"many\""));
    }

    @Test
    void a_file_without_a_name_is_a_read_error(@TempDir Path dir) throws Exception {
        final String report = PROLOG + "<coverage><project><file></file></project></coverage>";

        assertEquals(cannotRead(dir.resolve("build/clover.xml"), "a file element has no name"),
                refused(dir, report).getMessage());
    }

    @Test
    void a_count_past_the_last_line_is_dropped_and_a_huge_count_is_not_refused(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(method(4, "run", 3_000_000_000L), stmt(4, 3_000_000_000L), stmt(99, 0)).score(30.0);

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void an_external_entity_in_a_file_name_is_not_read(@TempDir Path dir) throws Exception {
        final Path secret = Files.writeString(dir.resolve("secret.txt"), "TOP-SECRET-TEXT");
        final String report = PROLOG + "<!DOCTYPE coverage [<!ENTITY xxe SYSTEM \"" + secret.toUri() + "\">]>"
                + "<coverage><project><file name=\"&xxe;\"></file></project></coverage>";

        final InvalidInput refusal = refused(dir, report);

        assertEquals(true, refusal.getMessage().startsWith("fast-crap: cannot read "));
        assertFalse(refusal.getMessage().contains("TOP-SECRET-TEXT"));
    }

    @Test
    void an_external_dtd_is_ignored(@TempDir Path dir) throws Exception {
        final String report = PROLOG + "<!DOCTYPE coverage SYSTEM \"file:///does/not/exist.dtd\"><coverage><project>"
                + "<file name=\"" + dir.resolve("src/A.php") + "\">" + String.join("", PhpProject.THIN_CLOVER)
                + "</file></project></coverage>";
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE);
        project.writeReport(report);

        assertEquals(1.0, ScoreRows.row(project.scoreReports(30.0, project.report()), RUN).coverage());
    }

    @Test
    @Timeout(10)
    void nested_entities_are_not_expanded(@TempDir Path dir) throws Exception {
        final String report = PROLOG + "<!DOCTYPE lolz [<!ENTITY lol \"lollollollollollollollollollol\">"
                + "<!ENTITY lol1 \"&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;\">"
                + "<!ENTITY lol2 \"&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;\">"
                + "<!ENTITY lol3 \"&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;\">]>"
                + "<coverage><project><file name=\"&lol3;\"></file></project></coverage>";

        assertEquals(true, refused(dir, report).getMessage().startsWith("fast-crap: cannot read "));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("truncatedReports")
    void a_truncated_report_is_a_read_error_with_its_cause(String label, String report, @TempDir Path dir)
            throws Exception {
        final String message = refused(dir, report).getMessage();

        assertTrue(message.startsWith("fast-crap: cannot read " + dir.resolve("build/clover.xml") + " ("), message);
        assertTrue(message.endsWith(")"), message);
    }

    static Stream<Arguments> truncatedReports() {
        return Stream.of(
                Arguments.of("before the project", PROLOG + "<coverage generated=\"1\">"),
                Arguments.of("inside a file", PROLOG + "<coverage><project><file name=\"/x/A.php\"><line num=\"1\""));
    }

    @Test
    void a_directory_is_not_a_report(@TempDir Path dir) {
        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> PhpProject.at(dir).scoreReports(30.0, dir));

        assertEquals(cannotRead(dir, "Is a directory"), refusal.getMessage());
    }

    @ParameterizedTest(name = "{index}")
    @ValueSource(strings = {"", "  \n\t "})
    void an_empty_report_asks_for_the_tests_to_run_again(String content, @TempDir Path dir) throws Exception {
        final Path report = PhpProject.at(dir).writeReport(content);

        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> PhpProject.at(dir).scoreReports(30.0, report));

        assertEquals("fast-crap: " + report + " is empty; run the tests again", refusal.getMessage());
    }

    @Test
    void the_higher_count_of_a_duplicate_position_wins_and_two_spellings_of_a_path_are_one_file(@TempDir Path dir)
            throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cloverNamed(dir + "/./src/A.php", method(4, "run", 1), stmt(4, 5), stmt(4, 0))
                .cloverNamed(dir + "/src/../src/A.php", stmt(4, 0)).score(30.0);

        assertEquals(1, result.scores().size());
        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void a_relative_report_path_is_read_from_the_working_directory() throws Exception {
        final Path dir = Files.createTempDirectory(Path.of("target"), "relative-report");
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new));
        project.writeReport();

        assertEquals(1.0, ScoreRows.row(project.scoreReports(30.0, project.report()), RUN).coverage());
    }

    @Test
    void a_source_outside_the_working_directory_is_named_by_its_absolute_path(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", "<?php\n$f = function () { return 1; };\n")
                .clover().score(30.0);

        assertEquals(List.of(dir.resolve("src/A.php").toString().replace('\\', '/') + "$closure@2"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
    }

    @Test
    void a_source_below_the_working_directory_is_named_by_its_relative_path() throws Exception {
        final Path dir = Files.createTempDirectory(Path.of("target"), "below-working-directory");
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", "<?php\n$f = function () { return 1; };\n")
                .clover().score(30.0);

        assertEquals(List.of(dir.resolve("src/A.php").toString().replace('\\', '/') + "$closure@2"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
    }
}
