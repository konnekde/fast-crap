package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.*;

class CloverReportTest {

    private static final String PROLOG = "<?xml version=\"1.0\"?>";

    private static final String RUN = "App\\A::run";

    private static final String FOUR_STATEMENTS = """
            <?php
            namespace App;
            class A {
                function run() {
                    $a = 1;
                    $b = 2;
                    return 3;
                }
            }
            """;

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

    @ParameterizedTest(name = "{0}")
    @MethodSource("condRows")
    void a_cond_line_is_a_hit_line_and_its_true_and_false_counts_are_its_branches(String label,
            CoverageKind kind, double expected, @TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", FOUR_STATEMENTS)
                .clover(method(4, "run", 1), stmt(5, 0), cond(6, 2, 1, 2)).coverage(kind).score(30.0);

        assertEquals(expected, ScoreRows.row(result, RUN).coverage(), 1e-9);
    }

    static Stream<Arguments> condRows() {
        return Stream.of(
                Arguments.of("by instruction the cond line is a statement: 1 of 2", CoverageKind.INSTRUCTION, 0.5),
                Arguments.of("by line the cond line is a line: 1 of 2", CoverageKind.LINE, 0.5),
                Arguments.of("by branch truecount 1 and falsecount 2 are one of three", CoverageKind.BRANCH,
                        1.0 / 3));
    }

    @Test
    void a_cond_line_of_10000_branches_is_read(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", FOUR_STATEMENTS)
                .clover(method(4, "run", 1), stmt(5, 0), cond(6, 2, 5000, 5000)).coverage(CoverageKind.BRANCH)
                .score(30.0);

        assertEquals(0.5, ScoreRows.row(result, RUN).coverage(), 1e-9);
    }

    @Test
    void the_php_fixture_by_line_has_the_values_it_has_by_instruction(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.fixtureIn(dir);

        final Map<String, Double> byInstruction = coverageByName(
                project.coverage(CoverageKind.INSTRUCTION).scoreReports(5.0, project.report()));
        final Map<String, Double> byLine = coverageByName(
                project.coverage(CoverageKind.LINE).scoreReports(5.0, project.report()));

        assertEquals(8, byLine.size());
        assertEquals(byInstruction, byLine);
    }

    private static Map<String, Double> coverageByName(ScoringResult result) {
        final Map<String, Double> byName = new HashMap<>();
        result.scores().forEach(score -> byName.put(score.id().displayName(), score.coverage()));
        return byName;
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("javascriptFixtureRows")
    void the_javascript_fixture_from_vitest_is_scored_by_the_lines_and_conditions_it_reports(String label,
            CoverageKind kind, Map<String, Double> expected, @TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.cloverFixtureIn(dir).coverage(kind);

        final ScoringResult result = project.scoreReports(5.0, project.cloverReport());

        assertEquals(expected, result.scores().stream().collect(Collectors.toMap(
                score -> score.id().displayName().substring(dir.toString().length()), MethodScore::coverage)));
    }

    static Stream<Arguments> javascriptFixtureRows() {
        return Stream.of(
                Arguments.of("by instruction: no call counts, so a function is its lines", CoverageKind.INSTRUCTION,
                        Map.of("/src/cart.js#Cart.constructor", 1.0, "/src/cart.js#Cart.get count", 1.0 / 3,
                                "/src/cart.js#Cart.total", 1.0, "/src/cart.js#Cart.total$arrow@13", 1.0,
                                "/src/cart.js#Cart.total$arrow@14:34", 1.0, "/src/cart.js#Cart.total$arrow@14:67", 1.0,
                                "/src/cart.js#Cart.describe", 0.1, "/src/format.js#formatPrice", 4.0 / 6,
                                "/src/format.js#clamp", 1.0)),
                Arguments.of("by branch: formatPrice hit its first branch and missed its second", CoverageKind.BRANCH,
                        Map.of("/src/cart.js#Cart.constructor", 1.0, "/src/cart.js#Cart.get count", 0.0,
                                "/src/cart.js#Cart.total", 1.0, "/src/cart.js#Cart.total$arrow@13", 1.0,
                                "/src/cart.js#Cart.total$arrow@14:34", 1.0, "/src/cart.js#Cart.total$arrow@14:67", 1.0,
                                "/src/cart.js#Cart.describe", 0.0, "/src/format.js#formatPrice", 0.5,
                                "/src/format.js#clamp", 0.0)));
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
    @Timeout(5)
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
                        "For input string: \"many\""),
                Arguments.of("a cond line of 10001 branches", cond(4, 1, 5000, 5001),
                        "a line has truecount=\"5000\" and falsecount=\"5001\", which count more than 10000 branches"),
                Arguments.of("a cond line of 18 digits is refused at once, not expanded",
                        cond(4, 1, 0, 999999999999999999L),
                        "a line has truecount=\"0\" and falsecount=\"999999999999999999\", which count more than "
                                + "10000 branches"));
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

        assertTrue(refusal.getMessage().startsWith("fast-crap: cannot read "));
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

        assertTrue(refused(dir, report).getMessage().startsWith("fast-crap: cannot read "));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("truncatedReports")
    void a_truncated_report_is_a_read_error_with_its_cause(String label, String report, @TempDir Path dir)
            throws Exception {
        final InvalidInput refusal = refused(dir, report);
        final String message = refusal.getMessage();

        assertTrue(message.startsWith("fast-crap: cannot read " + dir.resolve("build/clover.xml") + " ("), message);
        assertTrue(message.endsWith(")"), message);
        assertNotNull(refusal.getCause());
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
    void a_relative_source_path_is_resolved_against_the_base_directory(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).base(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cloverNamed("src/A.php", PhpProject.THIN_CLOVER.toArray(String[]::new));

        assertEquals(1.0, ScoreRows.row(project.score(30.0), RUN).coverage());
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
