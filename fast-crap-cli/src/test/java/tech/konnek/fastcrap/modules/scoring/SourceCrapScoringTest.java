package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;
import tech.konnek.fastcrap.modules.scoring.internal.*;
import tech.konnek.fastcrap.modules.scoring.internal.typescript.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static tech.konnek.fastcrap.modules.scoring.CoberturaXml.*;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.*;

class SourceCrapScoringTest {

    private static final String NAMED = "/does-not-exist/app";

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
    void a_cobertura_report_warns_once_per_report(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .file("src/B.php", "<?php\nnamespace App;\nclass B {\n    function go() { return 1; }\n}\n")
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)),
                        coberturaClass("src/B.php", coberturaMethod("go", hit(4, 1)), hit(4, 1)));

        final ScoringResult result = project.scoreCobertura(30.0);

        assertEquals(List.of(lineCoverageWarning(project.coberturaReport())), result.warnings());
    }

    @Test
    void a_method_whose_crap_equals_the_threshold_is_not_above_it(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).score(1.0);

        assertFalse(ScoreRows.row(result, "App\\A::run").aboveThreshold());
    }

    private static final String THREE_STATEMENTS_ON_TWO_LINES = "function f() {\n  a(); b();\n  c();\n}\n";

    private static IstanbulProject threeStatementsOnTwoLines(Path dir, IstanbulProject.Hit... more)
            throws Exception {
        final List<IstanbulProject.Hit> hits = new ArrayList<>(List.of(IstanbulProject.call(1, 9, 1),
                IstanbulProject.stmt(2, 2, 1), IstanbulProject.stmt(2, 8, 0), IstanbulProject.stmt(3, 2, 1)));
        hits.addAll(List.of(more));
        return IstanbulProject.at(dir).file("src/f.js", THREE_STATEMENTS_ON_TWO_LINES).istanbul(hits);
    }

    @Test
    void coverage_line_scores_by_line(@TempDir Path dir) throws Exception {
        final IstanbulProject project = threeStatementsOnTwoLines(dir);

        assertEquals(1.0, ScoreRows.row(project.coverage(CoverageKind.LINE).score(30.0), dir + "/src/f.js#f")
                .coverage());
        assertEquals(2.0 / 3, ScoreRows.row(project.coverage(CoverageKind.INSTRUCTION).score(30.0),
                dir + "/src/f.js#f").coverage(), 1e-9);
    }

    @Test
    void coverage_branch_scores_by_branch(@TempDir Path dir) throws Exception {
        final IstanbulProject project = threeStatementsOnTwoLines(dir, IstanbulProject.branch(2, 4, 1L),
                IstanbulProject.branch(3, 4, 0L));

        assertEquals(0.5, ScoreRows.row(project.coverage(CoverageKind.BRANCH).score(30.0), dir + "/src/f.js#f")
                .coverage());
    }

    private static String noBranchCoverage(Path report) {
        return "fast-crap: %s has no branch coverage; its functions score 100%% if called, else 0%%".formatted(report);
    }

    @Test
    void the_php_cobertura_fixture_by_branch_warns_that_it_has_no_branch_coverage_and_not_that_it_is_lines_only(
            @TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.coberturaFixtureIn(dir).coverage(CoverageKind.BRANCH);

        final ScoringResult result = project.scoreReports(5.0, project.coberturaReport());

        assertEquals(List.of(noBranchCoverage(project.coberturaReport())), result.warnings());
    }

    @Test
    void the_php_clover_fixture_by_branch_warns_first_that_it_has_no_branch_coverage(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.fixtureIn(dir).coverage(CoverageKind.BRANCH);
        final String broken = dir.toAbsolutePath() + "/src/Broken.php";

        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(List.of(noBranchCoverage(project.report()), "fast-crap: cannot parse " + broken
                + ":2:9 (no viable alternative at input '$abcd = ;'); scored as 10 x the threshold -- exclude it "
                + "with --exclude"), result.warnings());
    }

    @Test
    void an_istanbul_report_without_a_branch_map_by_branch_warns_that_it_has_no_branch_coverage(@TempDir Path dir)
            throws Exception {
        final String file = dir.resolve("src/one.js").toString();
        final IstanbulProject project = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .coverage(CoverageKind.BRANCH);
        project.writeReport("""
                {"%1$s":{"path":"%1$s",
                "statementMap":{"0":{"start":{"line":1,"column":17},"end":{"line":1,"column":18}}},
                "s":{"0":1},"fnMap":{"0":{"name":"one","decl":{"start":{"line":1,"column":9}}}},"f":{"0":1}}}
                """.formatted(file));

        final ScoringResult result = project.scoreReports(30.0, project.report());

        assertEquals(List.of(noBranchCoverage(project.report())), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, file + "#one").coverage());
    }

    @Test
    void a_report_with_branches_in_only_some_of_its_files_gets_no_warning(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/f.js", THREE_STATEMENTS_ON_TWO_LINES)
                .istanbul(IstanbulProject.call(1, 9, 1), IstanbulProject.branch(2, 4, 1L))
                .file("src/one.js", IstanbulProject.THIN_SOURCE).istanbul(IstanbulProject.THIN_COVERAGE)
                .coverage(CoverageKind.BRANCH);

        final ScoringResult result = project.scoreReports(30.0, project.writeReport());

        assertEquals(List.of(), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, dir + "/src/one.js#one").coverage());
    }

    @Test
    void the_cobertura_lines_only_warning_is_for_instruction_alone(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.coberturaFixtureIn(dir);

        final ScoringResult byInstruction = project.coverage(CoverageKind.INSTRUCTION).scoreReports(5.0,
                project.coberturaReport());
        final ScoringResult byLine = project.coverage(CoverageKind.LINE).scoreReports(5.0,
                project.coberturaReport());

        assertEquals(List.of(lineCoverageWarning(project.coberturaReport())), byInstruction.warnings());
        assertEquals(List.of(), byLine.warnings());
    }

    private static final IstanbulProject.Hit CALLED_F = IstanbulProject.call(1, 9, 1);

    private static List<IstanbulProject.Hit> threeStatementsOneBranch(long statementOnLine2, long statementOnLine3,
            Long... arms) {
        return List.of(CALLED_F, IstanbulProject.stmt(2, 2, statementOnLine2),
                IstanbulProject.stmt(3, 2, statementOnLine3), IstanbulProject.branch(2, 4, arms));
    }

    @Test
    void two_istanbul_reports_of_one_file_add_their_branches_and_their_lines(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/f.js", THREE_STATEMENTS_ON_TWO_LINES);
        final Path first = project.istanbul(threeStatementsOneBranch(1, 0, 1L, 0L, 0L)).writeReportNamed("a.json");
        final Path second = project.istanbul(threeStatementsOneBranch(0, 1, 0L, 1L, 0L))
                .writeReportNamed("b.json");
        final String row = dir + "/src/f.js#f";

        assertEquals(1.0 / 3, ScoreRows.row(project.coverage(CoverageKind.BRANCH).scoreReports(30.0, first), row)
                .coverage(), 1e-9);
        assertEquals(2.0 / 3, ScoreRows.row(project.scoreReports(30.0, first, second), row).coverage(), 1e-9);
        assertEquals(0.5, ScoreRows.row(project.coverage(CoverageKind.LINE).scoreReports(30.0, first), row)
                .coverage());
        assertEquals(1.0, ScoreRows.row(project.scoreReports(30.0, first, second), row).coverage());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/does-not-exist/ci/src/f.js", "{dir}/src/f.js"})
    void two_spellings_of_one_file_in_two_istanbul_reports_add_their_branches(String second, @TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/f.js", THREE_STATEMENTS_ON_TWO_LINES);
        final Path first = project.istanbulNamed(NAMED + "/src/f.js",
                threeStatementsOneBranch(1, 0, 1L, 0L, 0L).toArray(IstanbulProject.Hit[]::new))
                .writeReportNamed("a.json");
        final Path other = project.istanbulNamed(underDir(dir, second),
                threeStatementsOneBranch(0, 1, 0L, 1L, 0L).toArray(IstanbulProject.Hit[]::new))
                .writeReportNamed("b.json");

        final ScoringResult merged = project.coverage(CoverageKind.BRANCH).scoreReportsFrom(List.of(dir), 30.0,
                first, other);

        assertEquals(1, merged.scores().size());
        assertEquals(2.0 / 3, ScoreRows.row(merged, dir + "/src/f.js#f").coverage(), 1e-9);
    }

    @Test
    void two_spellings_of_one_file_inside_one_istanbul_report_add_their_branches(@TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/f.js", THREE_STATEMENTS_ON_TWO_LINES)
                .istanbulNamed(dir + "/./src/f.js",
                        threeStatementsOneBranch(1, 0, 1L, 0L, 0L).toArray(IstanbulProject.Hit[]::new))
                .istanbulNamed(dir + "/src/../src/f.js",
                        threeStatementsOneBranch(0, 1, 0L, 1L, 0L).toArray(IstanbulProject.Hit[]::new))
                .coverage(CoverageKind.BRANCH);

        final ScoringResult result = project.score(30.0);

        assertEquals(1, result.scores().size());
        assertEquals(2.0 / 3, ScoreRows.row(result, dir + "/src/f.js#f").coverage(), 1e-9);
    }

    @Test
    void two_cobertura_reports_of_one_line_with_one_of_two_branches_each_give_one_of_two(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE).cobertura(
                coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), branchLine(4, 1, "50% (1/2)")));
        final Path first = project.writeCobertura();
        final Path second = Files.copy(first, dir.resolve("b.xml"));

        final ScoringResult result = project.coverage(CoverageKind.BRANCH).scoreReports(30.0, first, second);

        assertEquals(0.5, ScoreRows.row(result, "App\\A::run").coverage());
    }

    @Test
    void a_branch_outside_every_function_adds_to_no_row(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir)
                .file("src/a.js", "x ? y : z;\nfunction f(a) { return a ? 1 : 2; }\n")
                .istanbul(IstanbulProject.call(2, 9, 1), IstanbulProject.branch(1, 0, 0L, 0L),
                        IstanbulProject.branch(2, 23, 1L)).coverage(CoverageKind.BRANCH).score(30.0);

        assertEquals(List.of(dir + "/src/a.js#f"), names(result));
        assertEquals(1.0, ScoreRows.row(result, dir + "/src/a.js#f").coverage());
    }

    @Test
    void a_decorator_is_not_the_member_by_line_or_by_branch(@TempDir Path dir) throws Exception {
        final String source = "class Cart {\n  @dec(a ? 1 : 2)\n  total() { return 1; }\n}\n";
        final IstanbulProject member = IstanbulProject.at(dir).file("src/a.ts", source)
                .istanbul(IstanbulProject.call(3, 2, 1), IstanbulProject.stmt(2, 2, 0),
                        IstanbulProject.stmt(3, 12, 1), IstanbulProject.branch(3, 12, 1L, 0L));
        final IstanbulProject decorated = IstanbulProject.at(dir).file("src/a.ts", source)
                .istanbul(IstanbulProject.call(3, 2, 1), IstanbulProject.stmt(2, 2, 0),
                        IstanbulProject.stmt(3, 12, 1), IstanbulProject.branch(3, 12, 1L, 0L),
                        IstanbulProject.branch(2, 8, 0L, 0L));
        final String row = dir + "/src/a.ts#Cart.total";

        assertEquals(1.0, ScoreRows.row(member.coverage(CoverageKind.LINE).score(30.0), row).coverage());
        assertEquals(0.5, ScoreRows.row(member.coverage(CoverageKind.BRANCH).score(30.0), row).coverage());
        assertEquals(0.5, ScoreRows.row(decorated.coverage(CoverageKind.BRANCH).score(30.0), row).coverage());
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(value = CoverageKind.class, names = {"LINE", "BRANCH"})
    void a_file_left_out_by_exclude_or_by_a_generated_marker_adds_no_row(CoverageKind kind, @TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/a.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).file("src/b.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE)
                .file("src/c.js", "// @generated\n" + IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.call(2, 9, 1), IstanbulProject.stmt(2, 17, 1)).coverage(kind);

        final ScoringResult result = project.scoreReportsFiltered(excluding(dir + "/src/b.js"), 30.0,
                project.writeReport());

        assertEquals(List.of(dir + "/src/a.js#one"), names(result));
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
    void the_php_fixture_end_to_end_from_cobertura(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.coberturaFixtureIn(dir);

        final ScoringResult result = project.scoreReports(5.0, project.coberturaReport());

        assertPhpFixtureRowsFromCobertura(result, project.coberturaReport());
    }

    @Test
    void a_php_fixture_report_from_a_container_is_scored_from_the_sources_with_the_warning(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.coberturaFixtureIn(dir, NAMED);

        final ScoringResult result = project.scoreReportsFrom(List.of(dir), 5.0, project.coberturaReport());

        assertPhpFixtureRowsFromCobertura(result, project.coberturaReport());
    }

    private static void assertPhpFixtureRowsFromCobertura(ScoringResult result, Path report) {
        // Against the Clover row: PHPUnit names no Broken.php, and mapper and doubler hold only the line of their
        // closure, which goes to the closure, so mapper scores 0.0 (CRAP 2.0, not 1.0).
        assertEquals(List.of("App\\Service\\Parser::parse", "App\\format_price", "App\\Service\\Parser::kind",
                "App\\Service\\Parser::doubler", "App\\Service\\Parser::doubler$arrow@36",
                "App\\Service\\Parser::mapper", "App\\Service\\Parser::mapper$closure@31"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of(6.0, 6.0, 3.0, 2.0, 2.0, 2.0, 1.0),
                result.scores().stream().map(MethodScore::crap).toList());
        assertEquals(List.of(4, 2, 3, 1, 1, 1, 1), result.scores().stream().map(MethodScore::complexity).toList());
        assertEquals(List.of(0.5, 0.0, 1.0, 0.0, 0.0, 0.0, 1.0),
                result.scores().stream().map(MethodScore::coverage).toList());
        final Summary summary = result.summary();
        assertEquals(7, summary.methods());
        assertEquals(2, summary.aboveThreshold());
        assertEquals(6.0, summary.highest(), 1e-9);
        assertEquals(2.0 + 4.0 / 5 + 2.0 + 2.0 / 5, summary.crapLoad(), 1e-9);
        assertEquals(100.0 * 2 / 7, summary.percentAboveThreshold(), 1e-9);
        assertEquals(List.of(lineCoverageWarning(report)), result.warnings());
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
    void the_javascript_fixture_end_to_end_from_cobertura(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.coberturaFixtureIn(dir);

        final ScoringResult result = project.scoreReports(5.0, project.coberturaReport());

        assertEquals(List.of("/src/cart.js#Cart.describe", "/src/cart.js#Cart.total",
                "/src/cart.js#Cart.total$arrow@14:34", "/src/format.js#formatPrice", "/src/cart.js#Cart.get count",
                "/src/format.js#clamp", "/src/cart.js#Cart.constructor", "/src/cart.js#Cart.total$arrow@13",
                "/src/cart.js#Cart.total$arrow@14:67"),
                result.scores().stream().map(score -> score.id().displayName().substring(dir.toString().length()))
                        .toList());
        assertEquals(List.of(3, 3, 3, 2, 1, 1, 1, 1, 1),
                result.scores().stream().map(MethodScore::complexity).toList());
        // describe, get count and clamp: the method's first line has hits="0", so 0%. total: the six lines of it
        // that no arrow holds are all hit. formatPrice: 4 of 6 lines. The arrows have lines and no method.
        final double[] coverage = {0.0, 1.0, 1.0, 2.0 / 3, 0.0, 0.0, 1.0, 1.0, 1.0};
        final double[] crap = {12.0, 3.0, 3.0, 2.0 + 4.0 / 27, 2.0, 2.0, 1.0, 1.0, 1.0};
        for (int i = 0; i < crap.length; i++) {
            assertEquals(coverage[i], result.scores().get(i).coverage(), 1e-9);
            assertEquals(crap[i], result.scores().get(i).crap(), 1e-9);
        }
        final Summary summary = result.summary();
        assertEquals(9, summary.methods());
        assertEquals(1, summary.aboveThreshold());
        assertEquals(12.0, summary.highest(), 1e-9);
        assertEquals(3.6, summary.crapLoad(), 1e-9);
        assertEquals(100.0 / 9, summary.percentAboveThreshold(), 1e-9);
        assertEquals(List.of(lineCoverageWarning(project.coberturaReport())), result.warnings());
    }

    @Test
    void the_typescript_fixture_end_to_end(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.typescriptFixtureIn(dir);

        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(List.of("/src/cart.ts#Cart.describe", "/src/cart.ts#Cart.total",
                "/src/cart.ts#Cart.total$arrow@34:34", "/src/format.ts#formatPrice", "/src/cart.ts#Cart.add",
                "/src/cart.ts#Cart.constructor", "/src/cart.ts#Cart.get count", "/src/cart.ts#Cart.onClick",
                "/src/cart.ts#Cart.total$arrow@33", "/src/cart.ts#Cart.total$arrow@34:75", "/src/cart.ts#log",
                "/src/shape.ts#Circle.area", "/src/shape.ts#Circle.constructor", "/src/shape.ts#Shape.describe",
                "/src/shape.ts#first"),
                result.scores().stream().map(score -> score.id().displayName().substring(dir.toString().length()))
                        .toList());
        assertEquals(List.of(3, 3, 3, 2, 2, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1),
                result.scores().stream().map(MethodScore::complexity).toList());
        final double[] expected = {12.0, 3.0 + 1.0 / 3, 3.0, 2.0 + 4.0 / 27, 2.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0,
                1.0, 1.0, 1.0};
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], result.scores().get(i).crap(), 1e-9);
        }
        assertEquals(0.0, result.scores().get(0).coverage());
        assertEquals(2.0 / 3, result.scores().get(1).coverage(), 1e-9);
        final Summary summary = result.summary();
        assertEquals(15, summary.methods());
        assertEquals(1, summary.aboveThreshold());
        assertEquals(12.0, summary.highest(), 1e-9);
        assertEquals(3.6, summary.crapLoad(), 1e-9);
        assertEquals(100.0 / 15, summary.percentAboveThreshold(), 1e-9);
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void the_react_fixture_end_to_end(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.reactFixtureIn(dir);

        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(List.of("/src/Menu.tsx#Menu$arrow@11", "/src/Menu.tsx#Menu$arrow@19", "/src/Menu.tsx#Menu",
                "/src/Badges.jsx#Badges", "/src/Menu.tsx#Menu$arrow@16", "/src/Badges.jsx#Badges$arrow@4",
                "/src/List.tsx#List", "/src/List.tsx#List$arrow@5"),
                result.scores().stream().map(score -> score.id().displayName().substring(dir.toString().length()))
                        .toList());
        assertEquals(List.of(2, 2, 5, 2, 1, 1, 1, 1),
                result.scores().stream().map(MethodScore::complexity).toList());
        final double[] expectedCoverage = {0.0, 0.0, 10.0 / 13, 1.0, 0.0, 1.0, 1.0, 1.0};
        final double[] expectedCrap = {6.0, 6.0, 675.0 / 2197 + 5, 2.0, 2.0, 1.0, 1.0, 1.0};
        for (int i = 0; i < expectedCrap.length; i++) {
            assertEquals(expectedCoverage[i], result.scores().get(i).coverage(), 1e-9);
            assertEquals(expectedCrap[i], result.scores().get(i).crap(), 1e-9);
        }
        final Summary summary = result.summary();
        assertEquals(8, summary.methods());
        assertEquals(3, summary.aboveThreshold());
        assertEquals(6.0, summary.highest(), 1e-9);
        assertEquals(4.8 + 15.0 / 13 + 1, summary.crapLoad(), 1e-9);
        assertEquals(37.5, summary.percentAboveThreshold(), 1e-9);
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void a_typescript_row_has_the_file_and_class_as_its_class_and_the_member_as_its_method(@TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.typescriptFixtureIn(dir);
        final ScoringResult result = project.scoreReports(5.0, project.report());
        final String cart = dir + "/src/cart.ts";

        assertEquals(new MethodId(cart + "#Cart", "total", "", cart + "#Cart.total", cart),
                ScoreRows.row(result, cart + "#Cart.total").id());
    }

    @Test
    void a_class_in_a_namespace_has_the_namespace_in_its_class(@TempDir Path dir) throws Exception {
        final String path = dir + "/src/shop.ts";
        final ScoringResult result = IstanbulProject.at(dir)
                .file("src/shop.ts", "namespace Shop {\n  export class Cart {\n    pay() { return 1; }\n  }\n}\n")
                .istanbul(IstanbulProject.call(3, 4, 1), IstanbulProject.stmt(3, 12, 1)).score(30.0);

        assertEquals(new MethodId(path + "#Shop.Cart", "pay", "", path + "#Shop.Cart.pay", path),
                ScoreRows.row(result, path + "#Shop.Cart.pay").id());
    }

    @Test
    void compiled_javascript_is_scored_as_javascript(@TempDir Path dir) throws Exception {
        final String compiled = dir.resolve("dist/cart.js").toString();
        final String position = "{\"line\":3,\"column\":%d}";
        final IstanbulProject project = IstanbulProject.at(dir)
                .file("src/cart.ts", "export class Cart {\n  total(discount?: number): number {\n"
                        + "    return discount ? 1 : 2;\n  }\n}\n")
                .file("dist/cart.js.map", "{\"version\":3,\"file\":\"cart.js\",\"sources\":[\"../src/cart.ts\"],"
                        + "\"mappings\":\"AAAA\"}\n")
                .file("dist/cart.js", "export class Cart {\n    total(discount) {\n"
                        + "        return discount ? 1 : 2;\n    }\n}\n//# sourceMappingURL=cart.js.map\n");
        project.writeReport("{\"" + compiled + "\":{\"path\":\"" + compiled + "\",\"statementMap\":{\"0\":{\"start\":"
                + position.formatted(8) + ",\"end\":" + position.formatted(32) + "}},\"s\":{\"0\":1},\"fnMap\":{\"0\":"
                + "{\"name\":\"total\",\"decl\":{\"start\":{\"line\":2,\"column\":4},"
                + "\"end\":{\"line\":2,\"column\":9}},\"loc\":{\"start\":{\"line\":2,\"column\":4},"
                + "\"end\":{\"line\":4,\"column\":5}},\"line\":2}},\"f\":{\"0\":1},"
                + "\"inputSourceMap\":{\"version\":3,\"sources\":[\"../src/cart.ts\"],\"mappings\":\"AAAA\"}}}");

        final ScoringResult result = project.scoreReports(30.0, project.report());

        assertEquals(List.of(compiled + "#Cart.total"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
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
    void a_cobertura_and_an_istanbul_report_of_one_file_add_their_counts(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.stmt(1, 17, 0), IstanbulProject.call(1, 9, 1))
                .cobertura(coberturaClass("src/one.js", coberturaMethod("one", hit(1, 1)), hit(1, 1)));
        final Path cobertura = project.writeCobertura();

        final ScoringResult result = project.scoreReports(30.0, project.writeReport(), cobertura);

        assertEquals(1, result.scores().size());
        assertEquals(0.5, ScoreRows.row(result, dir + "/src/one.js#one").coverage());
        assertEquals(List.of(lineCoverageWarning(cobertura)), result.warnings());
    }

    @Test
    void a_cobertura_and_a_clover_report_of_one_php_file_are_added(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cloverNamed(dir + "/src/A.php", stmt(4, 0), method(4, "run", 1))
                .cobertura(coberturaClass("src/../src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));
        final Path clover = project.writeReport();

        final ScoringResult result = project.scoreReports(30.0, clover,
                project.writeCobertura(sources(dir + "/.")));

        assertEquals(1, result.scores().size());
        assertEquals(1.0, ScoreRows.row(result, "App\\A::run").coverage());
    }

    @Test
    void every_cobertura_report_warns_once_in_the_order_given(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));
        final Path first = project.writeCobertura();
        final Path second = Files.copy(first, dir.resolve("b.xml"));

        final ScoringResult result = project.scoreReports(30.0, first, second);

        assertEquals(List.of(lineCoverageWarning(first), lineCoverageWarning(second)), result.warnings());
    }

    @Test
    void the_cobertura_warning_comes_before_every_other_warning(@TempDir Path dir) throws Exception {
        final String vue = dir.toAbsolutePath() + "/src/App.vue";
        final String broken = dir.toAbsolutePath() + "/src/Broken.php";
        final PhpProject project = PhpProject.at(dir).cloverNamed(vue, stmt(1, 1))
                .file("src/Broken.php", "<?php\n$abcd = ;\n")
                .cobertura(coberturaClass("src/Broken.php", "", hit(2, 0)));
        final Path clover = project.writeReport();
        final Path cobertura = project.writeCobertura();

        final ScoringResult result = project.scoreReports(30.0, clover, cobertura);

        assertEquals(List.of(lineCoverageWarning(cobertura), skipped(vue), "fast-crap: cannot parse " + broken
                + ":2:9 (no viable alternative at input '$abcd = ;'); scored as 10 x the threshold -- exclude it "
                + "with --exclude"), result.warnings());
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
    void a_report_naming_a_path_that_does_not_exist_is_scored_from_the_source_root(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cloverNamed(NAMED + "/src/A.php", PhpProject.THIN_CLOVER.toArray(String[]::new));
        final Path report = project.writeReport();

        final ScoringResult result = project.scoreReportsFrom(List.of(dir), 30.0, report);

        assertEquals(1.0, ScoreRows.row(result, "App\\A::run").coverage());
        assertEquals(List.of(), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("resolutions")
    void the_named_path_resolves_to(String label, String named, List<String> roots, Map<String, String> files,
            String method, String resolved, @TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir);
        for (Map.Entry<String, String> file : files.entrySet()) {
            if (file.getKey().endsWith("/")) {
                Files.createDirectories(dir.resolve(file.getKey()));
            } else {
                project.file(file.getKey(), phpClassWith(file.getValue()));
            }
        }
        final Path report = project.cloverNamed(underDir(dir, named), stmt(4, 1), method(4, "x", 1)).writeReport();

        final ScoringResult result = project.scoreReportsFrom(roots.stream().map(root -> Path.of(underDir(dir, root)))
                .toList(), 30.0, report);

        assertEquals(Stream.of("App\\A::" + method, underDir(dir, resolved) + "$closure@6").sorted().toList(),
                result.scores().stream().map(score -> score.id().displayName()).sorted().toList());
    }

    static Stream<Arguments> resolutions() {
        return Stream.of(
                Arguments.of("an existing path is kept, roots or not", "{dir}/src/A.php", List.of("{dir}/r"),
                        Map.of("src/A.php", "run", "r/src/A.php", "go"), "run", "{dir}/src/A.php"),
                Arguments.of("the longest suffix first within a root", NAMED + "/src/A.php", List.of("{dir}/r"),
                        Map.of("r/does-not-exist/app/src/A.php", "run", "r/A.php", "go"), "run",
                        "{dir}/r/does-not-exist/app/src/A.php"),
                Arguments.of("the second root matches", NAMED + "/src/A.php", List.of("{dir}/empty", "{dir}"),
                        Map.of("empty/.keep", "run", "src/A.php", "run"), "run", "{dir}/src/A.php"),
                Arguments.of("root order before suffix length", NAMED + "/src/A.php", List.of("{dir}/r1", "{dir}/r2"),
                        Map.of("r1/A.php", "go", "r2/src/A.php", "run"), "go", "{dir}/r1/A.php"),
                Arguments.of("the file name alone", NAMED + "/x/y/A.php", List.of("{dir}/r"),
                        Map.of("r/A.php", "run"), "run", "{dir}/r/A.php"),
                Arguments.of("a name made of the file name only", "/A.php", List.of("{dir}/r"),
                        Map.of("r/A.php", "run"), "run", "{dir}/r/A.php"),
                Arguments.of("a directory under a root is never a match", NAMED + "/src/A.php",
                        List.of("{dir}/r"), Map.of("r/src/A.php/", "", "r/A.php", "go"), "go", "{dir}/r/A.php"),
                Arguments.of("a directory at the named path is never a match", "{dir}/own/src/A.php",
                        List.of("{dir}/r"), Map.of("own/src/A.php/", "", "r/src/A.php", "run"), "run",
                        "{dir}/r/src/A.php"));
    }

    private static String underDir(Path dir, String path) {
        return path.replace("{dir}", dir.toString());
    }

    private static String phpClassWith(String method) {
        return "<?php\nnamespace App;\nclass A {\n    function %s() { return 1; }\n}\n$f = function () { return 1; };\n"
                .formatted(method);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rootsWithoutTheFile")
    void a_file_found_under_no_root_is_refused_naming_every_root(String label, List<String> roots, @TempDir Path dir)
            throws Exception {
        Files.writeString(dir.resolve("f.txt"), "x");
        final PhpProject project = PhpProject.at(dir).cloverNamed(NAMED + "/src/A.php", stmt(4, 1));
        final Path report = project.writeReport();
        final List<Path> given = roots.stream().map(root -> Path.of(underDir(dir, root))).toList();

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReportsFrom(given, 30.0,
                report));

        assertEquals("fast-crap: " + report + " names " + NAMED + "/src/A.php, which does not exist here or under "
                + "--sources " + given.stream().map(Path::toString).collect(Collectors.joining(", ")),
                refusal.getMessage());
        assertEquals(List.of(), refusal.warnings());
    }

    static Stream<Arguments> rootsWithoutTheFile() {
        return Stream.of(
                Arguments.of("a root without the file", List.of("{dir}")),
                Arguments.of("a root that does not exist", List.of("{dir}/gone")),
                Arguments.of("a root that is a file", List.of("{dir}/f.txt")),
                Arguments.of("two roots, both named in the order given", List.of("{dir}/gone", "{dir}/f.txt")));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"{t}", ".", "../{working}/{t}"})
    void a_root_below_the_working_directory_names_the_row_relatively(String root) throws Exception {
        final Path below = Files.createTempDirectory(Path.of("target"), "below-working-directory");
        final PhpProject project = PhpProject.at(below).file("src/A.php", phpClassWith("run"))
                .cloverNamed(NAMED + "/" + below + "/src/A.php", stmt(4, 1));
        final Path report = project.writeReport();
        final Path given = Path.of(root.replace("{t}", below.toString())
                .replace("{working}", Path.of("").toAbsolutePath().getFileName().toString()));

        final ScoringResult result = project.scoreReportsFrom(List.of(given), 30.0, report);

        assertEquals(List.of("App\\A::run", below + "/src/A.php$closure@6"),
                result.scores().stream().map(score -> score.id().displayName()).sorted().toList());
    }

    @Test
    void a_relative_root_is_resolved_against_the_base_directory(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).base(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cloverNamed(NAMED + "/src/A.php", method(4, "run", 1), stmt(4, 1));

        final ScoringResult result = project.scoreReportsFrom(List.of(Path.of(".")), 30.0, project.writeReport());

        assertEquals(1.0, ScoreRows.row(result, "App\\A::run").coverage());
    }

    @Test
    void a_root_reached_through_a_symlink_keeps_its_path(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("real/src/A.php", phpClassWith("run"))
                .cloverNamed(NAMED + "/src/A.php", stmt(4, 1));
        final Path link = Files.createSymbolicLink(dir.resolve("link"), dir.resolve("real"));
        final Path report = project.writeReport();

        final ScoringResult result = project.scoreReportsFrom(List.of(link), 30.0, report);

        assertEquals(List.of(dir + "/link/src/A.php$closure@6", "App\\A::run"),
                result.scores().stream().map(score -> score.id().displayName()).sorted().toList());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("istanbulKeys")
    void an_istanbul_key_is_re_rooted(String label, String key, String file, String source, String expected,
            @TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file(file, source)
                .istanbulNamed(key, IstanbulProject.THIN_COVERAGE.toArray(IstanbulProject.Hit[]::new));

        final ScoringResult result = project.scoreReportsFrom(List.of(dir), 30.0, project.writeReport());

        assertEquals(List.of(dir + expected),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(1.0, result.scores().get(0).coverage());
    }

    static Stream<Arguments> istanbulKeys() {
        return Stream.of(
                Arguments.of("a key that does not exist", NAMED + "/src/one.js", "src/one.js",
                        IstanbulProject.THIN_SOURCE, "/src/one.js#one"),
                Arguments.of("a relative key, absolutised against the working directory", "src/one.js", "src/one.js",
                        IstanbulProject.THIN_SOURCE, "/src/one.js#one"),
                Arguments.of("a component in a .tsx file", NAMED + "/src/One.tsx", "src/One.tsx",
                        "const One = () => <div/>;\n", "/src/One.tsx#One"));
    }

    @Test
    void a_not_parsed_row_carries_the_resolved_path(@TempDir Path dir) throws Exception {
        final String broken = dir + "/src/Broken.php";
        final PhpProject project = PhpProject.at(dir).file("src/Broken.php", "<?php\n$abcd = ;\n")
                .cloverNamed(NAMED + "/src/Broken.php", stmt(2, 0));

        final ScoringResult result = project.scoreReportsFrom(List.of(dir), 30.0, project.writeReport());

        assertEquals(broken, ScoreRows.row(result, broken + " (not parsed)").id().file());
        assertEquals(List.of("fast-crap: cannot parse " + broken + ":2:9 (no viable alternative at input "
                + "'$abcd = ;'); scored as 10 x the threshold -- exclude it with --exclude"), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"/does-not-exist/ci/src/A.php", "{dir}/src/A.php"})
    void two_named_paths_of_one_file_are_merged(String second, @TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE);
        final Path first = project.cloverNamed(NAMED + "/src/A.php", method(4, "run", 1), stmt(4, 0))
                .writeReportNamed("a.xml");
        final Path other = project.cloverNamed(underDir(dir, second), method(4, "run", 0), stmt(4, 1))
                .writeReportNamed("b.xml");
        final List<Path> roots = List.of(dir);

        assertEquals(0.0, ScoreRows.row(project.scoreReportsFrom(roots, 30.0, first), "App\\A::run").coverage());
        assertEquals(0.0, ScoreRows.row(project.scoreReportsFrom(roots, 30.0, other), "App\\A::run").coverage());
        final ScoringResult merged = project.scoreReportsFrom(roots, 30.0, first, other);
        assertEquals(1, merged.scores().size());
        assertEquals(1.0, ScoreRows.row(merged, "App\\A::run").coverage());
    }

    @Test
    void a_cobertura_report_with_one_source_is_re_rooted_like_any_other(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));
        final Path report = project.writeCobertura(sources(NAMED));

        final ScoringResult result = project.scoreReportsFrom(List.of(dir), 30.0, report);

        assertEquals(List.of("App\\A::run"), result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(1.0, ScoreRows.row(result, "App\\A::run").coverage());
        assertEquals(List.of(lineCoverageWarning(report)), result.warnings());
    }

    @Test
    void a_cobertura_file_under_the_second_source_is_not_found_under_the_roots(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("lib/A.php", PhpProject.THIN_SOURCE)
                .cobertura(coberturaClass("A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));
        final Path report = project.writeCobertura(sources(NAMED + "/src", NAMED + "/lib"));

        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> project.scoreReportsFrom(List.of(dir), 30.0, report));

        assertEquals("fast-crap: " + report + " names " + NAMED + "/src/A.php, which does not exist here or under "
                + "--sources " + dir, refusal.getMessage());
    }

    @Test
    void a_source_that_exists_but_cannot_be_read_is_a_read_error(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new));
        final Path source = dir.resolve("src/A.php");
        Files.setPosixFilePermissions(source, Set.of());
        assumeFalse(Files.isReadable(source));
        final Path report = project.writeReport();

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: cannot read " + source + " (" + source + ")", refusal.getMessage());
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

    @ParameterizedTest(name = "{0}")
    @MethodSource("skippedFiles")
    void a_file_of_another_extension_is_skipped_with_a_warning_and_the_rest_is_scored(String label, String named,
            List<String> roots, @TempDir Path dir) throws Exception {
        final String vue = underDir(dir, named);
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).cloverNamed(vue, stmt(1, 1));

        final ScoringResult result = project.scoreReportsFrom(roots.stream().map(root -> Path.of(underDir(dir, root)))
                .toList(), 30.0, project.writeReport());

        assertEquals(List.of("App\\A::run"), result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of(skipped(vue)), result.warnings());
    }

    static Stream<Arguments> skippedFiles() {
        return Stream.of(
                Arguments.of("no roots", "{dir}/src/App.vue", List.of()),
                Arguments.of("with roots given", NAMED + "/src/App.vue", List.of("{dir}")));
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

    @Test
    void a_parse_over_the_budget_is_one_not_parsed_row(@TempDir Path dir) throws Exception {
        final String path = dir.toAbsolutePath() + "/src/big.js";
        final String source = IntStream.range(0, 20_000).mapToObj(i -> "function f" + i + "() { return " + i + "; }\n")
                .collect(Collectors.joining());
        final IstanbulProject project = IstanbulProject.at(dir).file("src/big.js", source)
                .istanbul(IstanbulProject.stmt(1, 17, 1), IstanbulProject.call(1, 9, 1));

        final ScoringResult result = project.scoreReportsWithin(Duration.ZERO, 5.0, project.writeReport());

        assertEquals(List.of(path + " (not parsed)"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of("fast-crap: cannot parse " + path + ":1:1 (took longer than 0 s); scored as 10 x the "
                + "threshold -- exclude it with --exclude"), result.warnings());
    }

    @Test
    @Timeout(30)
    void a_parse_over_the_budget_is_stopped(@TempDir Path dir) throws Exception {
        IstanbulProject.at(dir.resolve("warm")).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).score(30.0);
        final String source = IntStream.range(0, 20_000).mapToObj(i -> "function f" + i + "() { return " + i + "; }\n")
                .collect(Collectors.joining());
        final IstanbulProject project = IstanbulProject.at(dir).file("src/big.js", source)
                .istanbul(IstanbulProject.stmt(1, 17, 1), IstanbulProject.call(1, 9, 1));
        final Set<Thread> before = parserThreads();

        project.scoreReportsWithin(Duration.ofMillis(200), 5.0, project.writeReport());

        assertNoParserStillRunningSince(before, PARSER_STOPS_WITHIN);
    }

    private static final Duration PARSER_STOPS_WITHIN = Duration.ofSeconds(3);

    private static final int PREDICTION_DEPTH = 10;

    private static final int LINES_THE_LEXER_NEEDS_SECONDS_FOR = 550_000;

    @Test
    @Timeout(30)
    void the_budget_stops_the_parse_phase(@TempDir Path dir) throws Exception {
        final String path = dir.toAbsolutePath() + "/src/big.ts";
        final String source = "const x = a\n[b] = function () {\n"
                + "subscribe({ next: (v) => {\n".repeat(PREDICTION_DEPTH) + "x();\n"
                + "} });\n".repeat(PREDICTION_DEPTH) + "};\n";
        final IstanbulProject project = IstanbulProject.at(dir).file("src/big.ts", source)
                .istanbul(IstanbulProject.stmt(1, 17, 1), IstanbulProject.call(1, 9, 1));
        final Set<Thread> before = parserThreads();

        final ScoringResult result = project.scoreReportsWithin(Duration.ofMillis(200), 5.0, project.writeReport());

        assertEquals(List.of(path + " (not parsed)"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of("fast-crap: cannot parse " + path + ":1:1 (took longer than 0 s); scored as 10 x the "
                + "threshold -- exclude it with --exclude"), result.warnings());
        assertNoParserStillRunningSince(before, PARSER_STOPS_WITHIN);
    }

    @Test
    @Timeout(30)
    void the_budget_stops_lexing(@TempDir Path dir) throws Exception {
        final String path = dir.toAbsolutePath() + "/src/big.ts";
        final IstanbulProject project = IstanbulProject.at(dir)
                .file("src/big.ts", "a / b / c;\n".repeat(LINES_THE_LEXER_NEEDS_SECONDS_FOR))
                .istanbul(IstanbulProject.stmt(1, 17, 1));
        final Set<Thread> before = parserThreads();

        final ScoringResult result = project.scoreReportsWithin(Duration.ofMillis(50), 5.0, project.writeReport());

        assertEquals(List.of(path + " (not parsed)"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of("fast-crap: cannot parse " + path + ":1:1 (took longer than 0 s); scored as 10 x the "
                + "threshold -- exclude it with --exclude"), result.warnings());
        assertNoParserStillRunningSince(before, Duration.ofMillis(500));
    }

    private static void assertNoParserStillRunningSince(Set<Thread> before, Duration within)
            throws InterruptedException {
        final Set<Thread> started = parserThreads();
        started.removeAll(before);
        for (Thread parser : started) {
            parser.join(within.toMillis());
            assertFalse(parser.isAlive());
        }
    }

    static final class InMemoryFunctionLister implements FunctionLister {

        private final FunctionLister typescript = new TypeScriptFunctions(Duration.ofSeconds(10));

        private final String misbehavingFile;

        private final Misbehaviour misbehaviour;

        InMemoryFunctionLister(String misbehavingFile, Misbehaviour misbehaviour) {
            this.misbehavingFile = misbehavingFile;
            this.misbehaviour = misbehaviour;
        }

        @FunctionalInterface
        interface Misbehaviour {

            List<SourceFunction> listing(String path, String text) throws UnparseableSource;
        }

        @Override
        public boolean reads(String path) {
            return typescript.reads(path);
        }

        @Override
        public boolean generated(String path, String text) throws UnparseableSource {
            return typescript.generated(path, text);
        }

        @Override
        public List<SourceFunction> functions(String path, String text) throws UnparseableSource {
            return path.endsWith(misbehavingFile) ? misbehaviour.listing(path, text) : typescript.functions(path, text);
        }
    }

    private static IstanbulProject typescriptFilesNamed(Path dir, String file) throws Exception {
        return IstanbulProject.at(dir)
                .file(file, IstanbulProject.THIN_TYPESCRIPT_SOURCE).istanbul(IstanbulProject.THIN_TYPESCRIPT_COVERAGE)
                .file("src/one.ts", IstanbulProject.THIN_TYPESCRIPT_SOURCE)
                .istanbul(IstanbulProject.THIN_TYPESCRIPT_COVERAGE);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("misbehaviours")
    @Timeout(30)
    void a_file_the_lister_cannot_finish_is_one_not_parsed_row_and_the_other_files_are_scored(String label,
            InMemoryFunctionLister.Misbehaviour misbehaviour, String reason, @TempDir Path dir) throws Exception {
        final String bad = dir.toAbsolutePath() + "/src/bad.ts";
        final IstanbulProject project = typescriptFilesNamed(dir, "src/bad.ts");

        final ScoringResult result = project.scoreReportsThrough(new InMemoryFunctionLister("src/bad.ts",
                misbehaviour), 5.0, project.writeReport());

        assertEquals(List.of(bad + " (not parsed)", dir.toAbsolutePath() + "/src/one.ts#one"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(1.0, ScoreRows.row(result, dir.toAbsolutePath() + "/src/one.ts#one").coverage());
        assertEquals(List.of("fast-crap: cannot parse " + bad + ":1:1 (" + reason + "); scored as 10 x the "
                + "threshold -- exclude it with --exclude"), result.warnings());
    }

    static Stream<Arguments> misbehaviours() {
        final Parsing<TypeScriptParser> blocked = new Parsing<>(TypeScriptLexer::new, TypeScriptParser::new,
                TypeScriptParser::program, token -> 0, Duration.ofMillis(100));
        return Stream.of(
                Arguments.of("a lister that crashes", (InMemoryFunctionLister.Misbehaviour) (path, text) -> {
                    throw new IllegalStateException("boom");
                }, "internal error: java.lang.IllegalStateException: boom"),
                Arguments.of("a lister that blocks past the budget",
                        (InMemoryFunctionLister.Misbehaviour) (path, text) ->
                                blocked.run(path, text, tree -> neverFinishes()),
                        "took longer than 0 s"));
    }

    private static List<SourceFunction> neverFinishes() {
        try {
            new CountDownLatch(1).await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return List.of();
    }

    private static Set<Thread> parserThreads() {
        return Thread.getAllStackTraces().keySet().stream().filter(thread -> "source-parser".equals(thread.getName()))
                .collect(Collectors.toSet());
    }

    private static final String GO_SOURCE = "<?php\nnamespace App;\nclass B {\n    function go() { return 1; }\n}\n";

    private static ClassFilter excluding(String... globs) {
        return new ClassFilter(List.of(), List.of(globs));
    }

    private static List<String> names(ScoringResult result) {
        return result.scores().stream().map(score -> score.id().displayName()).toList();
    }

    @Test
    void an_excluded_file_gives_no_row(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).file("src/B.php", GO_SOURCE)
                .clover(method(4, "go", 1), stmt(4, 1));

        final ScoringResult result = project.scoreReportsFiltered(excluding(dir + "/src/B.php"), 30.0,
                project.writeReport());

        assertEquals(List.of("App\\A::run"), names(result));
    }

    @Test
    void an_excluded_file_is_not_parsed(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new))
                .file("src/Broken.php", "<?php\n$abcd = ;\n").clover(stmt(2, 0));

        final ScoringResult result = project.scoreReportsFiltered(excluding(dir + "/src/Broken.php"), 30.0,
                project.writeReport());

        assertEquals(List.of("App\\A::run"), names(result));
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void an_excluded_file_is_not_read(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).file("src/B.php", GO_SOURCE)
                .clover(method(4, "go", 1), stmt(4, 1));
        final Path unreadable = dir.resolve("src/B.php");
        Files.setPosixFilePermissions(unreadable, Set.of());
        assumeFalse(Files.isReadable(unreadable));

        final ScoringResult result = project.scoreReportsFiltered(excluding(dir + "/src/B.php"), 30.0,
                project.writeReport());

        assertEquals(List.of("App\\A::run"), names(result));
    }

    @Test
    void an_excluded_file_that_exists_nowhere_gives_no_error(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new))
                .cloverNamed(NAMED + "/src/gen/A.php", stmt(4, 1));

        final ScoringResult result = project.scoreReportsFiltered(excluding("**/gen/**"), 30.0,
                project.writeReport());

        assertEquals(List.of("App\\A::run"), names(result));
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void a_file_that_exists_nowhere_is_matched_on_the_path_the_report_names(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new))
                .cloverNamed(NAMED + "/src/gen/A.php", stmt(4, 1));
        final Path report = project.writeReport();

        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> project.scoreReportsFiltered(excluding("src/gen/**"), 30.0, report));

        assertEquals("fast-crap: " + report + " names " + NAMED + "/src/gen/A.php, which does not exist; give "
                + "--sources <dir> when the tests ran elsewhere", refusal.getMessage());
    }

    @Test
    void an_excluded_file_of_another_extension_is_not_skipped_with_a_warning(@TempDir Path dir) throws Exception {
        final String vue = dir.toAbsolutePath() + "/src/App.vue";
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).cloverNamed(vue, stmt(1, 1));
        final Path report = project.writeReport();

        assertEquals(List.of(), project.scoreReportsFiltered(excluding("**/*.vue"), 30.0, report).warnings());
        assertEquals(List.of(skipped(vue)), project.scoreReportsFiltered(excluding(), 30.0, report).warnings());
    }

    @Test
    void a_cobertura_report_is_filtered_on_the_joined_path(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .file("src/B.php", GO_SOURCE)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)),
                        coberturaClass("src/B.php", coberturaMethod("go", hit(4, 1)), hit(4, 1)));
        final Path report = project.writeCobertura();

        final ScoringResult result = project.scoreReportsFiltered(excluding(dir + "/src/B.php"), 30.0, report);

        assertEquals(List.of("App\\A::run"), names(result));
        assertEquals(List.of(lineCoverageWarning(report)), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("everythingLeftOut")
    void everything_left_out_is_the_no_functions_error_with_the_warnings_so_far(String label, String first,
            String second, ClassFilter filter, @TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", first).clover(stmt(1, 1))
                .file("src/B.php", second).clover(stmt(1, 1))
                .cobertura(coberturaClass("src/A.php", "", hit(1, 1)), coberturaClass("src/B.php", "", hit(1, 1)));
        final Path clover = project.writeReport();
        final Path cobertura = project.writeCobertura();

        final InvalidInput fromClover = assertThrows(InvalidInput.class,
                () -> project.scoreReportsFiltered(filter, 30.0, clover));
        final InvalidInput fromCobertura = assertThrows(InvalidInput.class,
                () -> project.scoreReportsFiltered(filter, 30.0, cobertura));

        assertEquals("fast-crap: no functions to score in " + clover, fromClover.getMessage());
        assertEquals(List.of(), fromClover.warnings());
        assertEquals("fast-crap: no functions to score in " + cobertura, fromCobertura.getMessage());
        assertEquals(List.of(lineCoverageWarning(cobertura)), fromCobertura.warnings());
    }

    static Stream<Arguments> everythingLeftOut() {
        final String generated = PhpProject.THIN_SOURCE.replace("<?php\n", "<?php\n/** @generated */\n");
        final String generatedSibling = GO_SOURCE.replace("<?php\n", "<?php\n/** @generated */\n");
        return Stream.of(
                Arguments.of("every file excluded", PhpProject.THIN_SOURCE, GO_SOURCE, excluding("**/src/**")),
                Arguments.of("an include that matches nothing", PhpProject.THIN_SOURCE, GO_SOURCE,
                        new ClassFilter(List.of("**/nothing/**"), List.of())),
                Arguments.of("every file generated", generated, generatedSibling, excluding()),
                Arguments.of("one file excluded and one generated", generated, GO_SOURCE, excluding("**/B.php")));
    }

    private static String skipped(String path) {
        return "fast-crap: skipped " + path + " -- not a PHP, JavaScript or TypeScript file";
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("filtersOnTheRelativePath")
    void a_row_is_named_and_filtered_relative_to_the_base_directory(String label, List<String> includes,
            @TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).base(dir)
                .file("src/A.php", "<?php\n$f = function () { return 1; };\n").clover();

        final ScoringResult result = project.scoreReportsFiltered(new ClassFilter(includes, List.of()), 30.0,
                project.writeReport());

        assertEquals(List.of("src/A.php$closure@2"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
    }

    static Stream<Arguments> filtersOnTheRelativePath() {
        return Stream.of(
                Arguments.of("no filter", List.of()),
                Arguments.of("a glob on the path relative to the base", List.of("src/**")));
    }
}
