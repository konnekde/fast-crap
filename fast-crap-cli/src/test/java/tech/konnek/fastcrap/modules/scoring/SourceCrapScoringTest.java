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
import static tech.konnek.fastcrap.modules.scoring.CoberturaXml.*;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.*;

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
        assertEquals(List.of(lineCoverageWarning(project.coberturaReport())), result.warnings());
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

    private static String skipped(String path) {
        return "fast-crap: skipped " + path + " -- not a PHP, JavaScript or TypeScript file";
    }
}
