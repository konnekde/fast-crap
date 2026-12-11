package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.method;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.stmt;

class SourceCrapScoringTest {

    private static final String TWO_STATEMENTS = """
            <?php
            namespace App;
            class A {
                function run($x) {
                    if ($x) { return 1; }
                    return 2;
                }
            }
            """;

    @Test
    void one_method_end_to_end(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).score(30.0);

        assertEquals(1.0, ScoreRows.row(result, "App\\A::run").crap());
        assertEquals(1, result.summary().methods());
        assertEquals(0, result.summary().aboveThreshold());
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void a_method_whose_crap_equals_the_threshold_is_not_above_it(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).score(1.0);

        assertFalse(ScoreRows.row(result, "App\\A::run").aboveThreshold());
    }

    @Test
    void the_fixture_end_to_end(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.fixtureIn(dir);
        final String broken = dir.toAbsolutePath() + "/src/Broken.php";

        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(List.of(broken + " (not parsed)", "App\\Service\\Parser::parse", "App\\format_price",
                "App\\Service\\Parser::kind", "App\\Service\\Parser::doubler",
                "App\\Service\\Parser::doubler$arrow@36", "App\\Service\\Parser::mapper",
                "App\\Service\\Parser::mapper$closure@31"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of(50.0, 6.0, 6.0, 3.0, 2.0, 2.0, 1.0, 1.0),
                result.scores().stream().map(MethodScore::crap).toList());
        assertEquals(List.of(0, 4, 2, 3, 1, 1, 1, 1),
                result.scores().stream().map(MethodScore::complexity).toList());
        assertEquals(new Summary(8, 3, 50.0, 15.2, 37.5, 5.0, CoverageKind.INSTRUCTION), result.summary());
        assertEquals(List.of("fast-crap: cannot parse " + broken + ":2:9 (no viable alternative at input "
                + "'$abcd = ;'); scored as 10 x the threshold -- exclude it with --exclude"), result.warnings());
    }

    @Test
    void the_javascript_fixture_end_to_end(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.fixtureIn(dir);

        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(List.of("/src/cart.js#Cart.describe", "/src/cart.js#Cart.total",
                "/src/cart.js#Cart.total$arrow@14:34", "/src/format.js#formatPrice", "/src/cart.js#Cart.get count",
                "/src/format.js#clamp", "/src/cart.js#Cart.constructor", "/src/cart.js#Cart.total$arrow@13",
                "/src/cart.js#Cart.total$arrow@14:67"),
                result.scores().stream().map(score -> score.id().displayName().substring(dir.toString().length()))
                        .toList());
        assertEquals(List.of(3, 3, 3, 2, 1, 1, 1, 1, 1),
                result.scores().stream().map(MethodScore::complexity).toList());
        final double[] expected = {12.0, 3.0, 3.0, 2.0 + 4.0 / 27, 2.0, 2.0, 1.0, 1.0, 1.0};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], result.scores().get(i).crap(), 1e-9);
        }
        final Summary summary = result.summary();
        assertEquals(9, summary.methods());
        assertEquals(1, summary.aboveThreshold());
        assertEquals(12.0, summary.highest(), 1e-9);
        assertEquals(3.6, summary.crapLoad(), 1e-9);
        assertEquals(100.0 / 9, summary.percentAboveThreshold(), 1e-9);
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void a_javascript_row_has_the_file_and_class_as_its_class_and_the_member_as_its_method(@TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.fixtureIn(dir);
        final ScoringResult result = project.scoreReports(5.0, project.report());
        final String cart = dir + "/src/cart.js";

        assertEquals(new MethodId(cart + "#Cart", "total", "", cart + "#Cart.total", cart),
                ScoreRows.row(result, cart + "#Cart.total").id());
        assertEquals(new MethodId(cart + "#Cart", "total$arrow@13", "", cart + "#Cart.total$arrow@13", cart),
                ScoreRows.row(result, cart + "#Cart.total$arrow@13").id());
        assertEquals(new MethodId(dir + "/src/format.js", "clamp", "", dir + "/src/format.js#clamp",
                dir + "/src/format.js"),
                ScoreRows.row(result, dir + "/src/format.js#clamp").id());
    }

    @Test
    void a_php_row_has_the_namespaced_class_the_method_and_no_descriptor(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.fixtureIn(dir);

        final MethodId id = ScoreRows.row(project.scoreReports(5.0, project.report()), "App\\Service\\Parser::parse")
                .id();

        assertEquals(new MethodId("App\\Service\\Parser", "parse", "", "App\\Service\\Parser::parse", ""), id);
    }

    @Test
    void two_reports_of_one_file_add_their_counts(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", TWO_STATEMENTS);
        final Path first = project.clover(method(4, "run", 1), stmt(5, 1), stmt(6, 0)).writeReportNamed("a.xml");
        final Path second = project.clover(method(4, "run", 0), stmt(5, 0), stmt(6, 1)).writeReportNamed("b.xml");

        assertEquals(0.5, ScoreRows.row(project.scoreReports(30.0, first), "App\\A::run").coverage());
        assertEquals(1.0, ScoreRows.row(project.scoreReports(30.0, first, second), "App\\A::run").coverage());
    }

    @Test
    void a_missing_report_is_a_read_error_with_the_jdk_cause(@TempDir Path dir) {
        final Path report = dir.resolve("build/clover.xml");

        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> PhpProject.at(dir).scoreReports(30.0, report));

        assertEquals("fast-crap: cannot read " + report + " (" + report + ")", refusal.getMessage());
    }

    @Test
    void a_report_in_an_unknown_format_names_the_three_known_ones(@TempDir Path dir) throws Exception {
        final Path report = Files.writeString(dir.resolve("x.json"), "{\"a\":1}");

        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> PhpProject.at(dir).scoreReports(30.0, report));

        assertEquals("fast-crap: " + report + " is not a Clover XML, Cobertura XML or Istanbul JSON coverage report",
                refusal.getMessage());
    }

    @Test
    void a_named_source_that_does_not_exist_is_fatal_even_beside_a_good_file(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new))
                .cloverNamed(dir.toAbsolutePath() + "/src/Parser.php", stmt(1, 1));
        final Path report = project.writeReport();

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: " + report + " names " + dir.toAbsolutePath() + "/src/Parser.php, which does not "
                + "exist; give --sources <dir> when the tests ran elsewhere", refusal.getMessage());
    }

    @Test
    void a_report_without_files_has_nothing_to_score(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir);
        final Path report = project.writeReport();

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: no functions to score in " + report, refusal.getMessage());
        assertEquals(List.of(), refusal.warnings());
    }

    @Test
    void several_reports_without_functions_are_named_in_order_and_the_warnings_come_with_the_error(
            @TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir);
        final String vue = dir.toAbsolutePath() + "/src/App.vue";
        final Path first = project.cloverNamed(vue, stmt(1, 1)).writeReportNamed("a.xml");
        final Path second = project.writeReportNamed("b.xml");

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, first, second));

        assertEquals("fast-crap: no functions to score in " + first + ", " + second, refusal.getMessage());
        assertEquals(List.of(skipped(vue)), refusal.warnings());
    }

    @Test
    void a_file_of_another_extension_is_skipped_with_a_warning_and_the_rest_is_scored(@TempDir Path dir)
            throws Exception {
        final String vue = dir.toAbsolutePath() + "/src/App.vue";

        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).cloverNamed(vue, stmt(1, 1)).score(30.0);

        assertEquals(List.of("App\\A::run"), result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of(skipped(vue)), result.warnings());
    }

    @Test
    void warnings_come_in_the_order_of_the_report(@TempDir Path dir) throws Exception {
        final String vue = dir.toAbsolutePath() + "/src/App.vue";
        final String broken = dir.toAbsolutePath() + "/src/Broken.php";

        final ScoringResult result = PhpProject.at(dir).cloverNamed(vue, stmt(1, 1))
                .file("src/Broken.php", "<?php\n$abcd = ;\n").clover().score(30.0);

        assertEquals(List.of(skipped(vue), "fast-crap: cannot parse " + broken + ":2:9 (no viable alternative at "
                + "input '$abcd = ;'); scored as 10 x the threshold -- exclude it with --exclude"),
                result.warnings());
    }

    private static String skipped(String path) {
        return "fast-crap: skipped " + path + " -- not a PHP, JavaScript or TypeScript file";
    }
}
