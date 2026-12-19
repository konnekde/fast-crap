package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;
import static tech.konnek.fastcrap.modules.scoring.CoberturaXml.*;

class CoberturaReportTest {

    private static final String PROLOG = "<?xml version=\"1.0\"?>";

    private static final String RUN = "App\\A::run";

    private static String cannotRead(Path report, String cause) {
        return "fast-crap: cannot read " + report + " (" + cause + ")";
    }

    private static InvalidInput refused(Path dir, String reportText) throws IOException {
        final PhpProject project = PhpProject.at(dir);
        project.writeCoberturaReport(reportText);
        return assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, project.coberturaReport()));
    }

    private static final String RUN_OF_FOUR_LINES = """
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

    @Test
    void a_cobertura_report_is_read(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)))
                .scoreCobertura(30.0);

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void a_report_whose_first_child_is_packages_is_read(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE).cobertura(
                coberturaClass(dir + "/src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));

        final ScoringResult result = project.scoreReports(30.0, project.writeCobertura(""));

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void a_clover_report_is_still_read_as_clover(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).score(30.0);

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
        assertEquals(List.of(), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"<coverage><foo/></coverage>", "<coverage/>"})
    void a_coverage_root_without_a_known_first_child_is_not_a_known_format(String content, @TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.at(dir);
        final Path report = project.writeCoberturaReport(content);

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: " + report + " is not a Clover XML, Cobertura XML or Istanbul JSON coverage report",
                refusal.getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("reportsWithoutClasses")
    void a_report_without_classes_has_nothing_to_score_and_still_warns(String label, String content,
            @TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.at(dir);
        final Path report = project.writeCoberturaReport(content);

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: no functions to score in " + report, refusal.getMessage());
        assertEquals(List.of(lineCoverageWarning(report)), refusal.warnings());
    }

    static Stream<Arguments> reportsWithoutClasses() {
        return Stream.of(
                Arguments.of("empty sources and packages", "<coverage><sources/><packages/></coverage>"),
                Arguments.of("a source and no packages",
                        "<coverage><sources><source>x</source></sources></coverage>"));
    }

    @Test
    void a_byte_order_mark_before_the_prolog_is_read(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE);
        final Path report = project.writeCoberturaReport("\uFEFF" + document(sources(dir.toString()),
                List.of(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)))));

        assertEquals(1.0, ScoreRows.row(project.scoreReports(30.0, report), RUN).coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("doctypes")
    @Timeout(10)
    void a_doctype_is_ignored_and_never_fetched(String label, String doctype, @TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE);
        final Path report = project.writeCoberturaReport(document(sources(dir.toString()),
                List.of(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1))))
                .replace("<coverage>", doctype + "<coverage>"));

        assertEquals(1.0, ScoreRows.row(project.scoreReports(30.0, report), RUN).coverage());
    }

    static Stream<Arguments> doctypes() {
        return Stream.of(
                Arguments.of("the one istanbul-reports writes",
                        "<!DOCTYPE coverage SYSTEM \"http://cobertura.sourceforge.net/xml/coverage-04.dtd\">"),
                Arguments.of("a file that does not exist", "<!DOCTYPE coverage SYSTEM \"file:///does/not/exist.dtd\">"),
                Arguments.of("a refused port", "<!DOCTYPE coverage SYSTEM \"http://127.0.0.1:1/coverage-04.dtd\">"));
    }

    @Test
    void the_source_that_holds_the_file_is_used(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE).cobertura(
                coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));

        final ScoringResult result = project.scoreReports(30.0,
                project.writeCobertura(sources("/does-not-exist", dir.toString())));

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void the_first_source_that_holds_the_file_wins(@TempDir Path dir) throws Exception {
        final String go = "<?php\nnamespace App;\nclass A {\n    function go() { return 1; }\n}\n";
        PhpProject.at(dir.resolve("two")).file("src/A.php", go);
        final PhpProject project = PhpProject.at(dir.resolve("one")).file("src/A.php", PhpProject.THIN_SOURCE)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));

        final ScoringResult result = project.scoreReports(30.0,
                project.writeCobertura(sources(dir.resolve("one").toString(), dir.resolve("two").toString())));

        assertEquals(List.of(RUN), result.scores().stream().map(score -> score.id().displayName()).toList());
    }

    @Test
    void a_file_no_source_holds_is_named_under_the_first_source(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).cobertura(
                coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));
        final Path report = project.writeCobertura(sources(dir.resolve("one").toString(),
                dir.resolve("two").toString()));

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: %s names %s, which does not exist; give --sources <dir> when the tests ran elsewhere"
                .formatted(report, dir.resolve("one/src/A.php")), refusal.getMessage());
        assertEquals(List.of(), refusal.warnings());
    }

    @Test
    void an_absolute_filename_is_not_joined_to_the_source(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE).cobertura(
                coberturaClass(dir + "/src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));

        final ScoringResult result = project.scoreReports(30.0,
                project.writeCobertura(sources(dir.resolve("elsewhere").toString())));

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("relativeSources")
    void a_path_below_the_working_directory_is_read_from_it(String label, String sources) throws Exception {
        final Path dir = Files.createTempDirectory(Path.of("target"), "relative-cobertura");
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE).cobertura(
                coberturaClass(dir + "/src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));
        project.writeCobertura(sources);

        final ScoringResult result = project.scoreReports(30.0, project.coberturaReport());

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
        assertEquals(List.of(lineCoverageWarning(project.coberturaReport())), result.warnings());
    }

    static Stream<Arguments> relativeSources() {
        return Stream.of(
                Arguments.of("no sources", ""),
                Arguments.of("a dot as the source", sources(".")));
    }

    @Test
    void a_relative_filename_without_sources_is_resolved_against_the_base_directory(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.at(dir).base(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));

        final ScoringResult result = project.scoreReports(30.0, project.writeCobertura(""));

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void two_spellings_of_one_path_are_one_file(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE).cobertura(
                coberturaClass("../src/A.php", "", hit(4, 1)),
                coberturaClass("./src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 0)));

        final ScoringResult result = project.scoreReports(30.0,
                project.writeCobertura(sources(dir + "/src/", dir.toString())));

        assertEquals(List.of(RUN), result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void a_predefined_entity_in_a_source_is_read(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir.resolve("R&D")).file("src/A.php", PhpProject.THIN_SOURCE)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));

        final ScoringResult result = project.scoreReports(30.0,
                project.writeCobertura("<sources><source>" + dir + "/R&amp;D</source></sources>"));

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void two_classes_of_one_file_are_scored_by_their_own_lines(@TempDir Path dir) throws Exception {
        final String two = "<?php\nnamespace App;\nclass A {\n    function run() { return 1; }\n}\n"
                + "class B {\n    function go() { return 1; }\n}\n";
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", two).cobertura(
                coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)),
                coberturaClass("src/A.php", coberturaMethod("go", hit(7, 0)), hit(7, 0))).scoreCobertura(30.0);

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
        assertEquals(0.0, ScoreRows.row(result, "App\\B::go").coverage());
    }

    @Test
    void a_jsx_and_a_tsx_file_are_scored(@TempDir Path dir) throws Exception {
        final String component = "function One() { return <div/>; }\n";
        final ScoringResult result = IstanbulProject.at(dir).file("src/one.jsx", component)
                .file("src/one.tsx", component).cobertura(
                        coberturaClass("src/one.jsx", coberturaMethod("One", hit(1, 1)), hit(1, 1)),
                        coberturaClass("src/one.tsx", coberturaMethod("One", hit(1, 1)), hit(1, 1)))
                .scoreCobertura(30.0);

        assertEquals(List.of(dir + "/src/one.jsx#One", dir + "/src/one.tsx#One"),
                result.scores().stream().map(score -> score.id().displayName()).sorted().toList());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lineRows")
    void a_method_is_scored_by_its_class_lines_and_the_hits_of_its_first_line(String label, String method,
            List<String> lines, double expected, @TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", RUN_OF_FOUR_LINES)
                .cobertura(coberturaClass("src/A.php", method, lines.toArray(String[]::new))).scoreCobertura(30.0);

        assertEquals(expected, ScoreRows.row(result, RUN).coverage(), 1e-9);
    }

    static Stream<Arguments> lineRows() {
        return Stream.of(
                Arguments.of("line coverage", coberturaMethod("run", hit(4, 1)),
                        List.of(hit(4, 1), hit(5, 1), hit(6, 0), hit(7, 0)), 0.5),
                Arguments.of("a duplicate line keeps the higher count", coberturaMethod("run", hit(4, 5)),
                        List.of(hit(4, 5), hit(4, 0), hit(5, 0)), 0.5),
                Arguments.of("method lines are not statements", coberturaMethod("run", hit(4, 1)),
                        List.of(hit(5, 1), hit(6, 0)), 0.5),
                Arguments.of("only the first method line is the call", coberturaMethod("run", hit(4, 0), hit(5, 1)),
                        List.of(hit(4, 1), hit(5, 1)), 0.0),
                Arguments.of("a method with 0 hits scores 0%", coberturaMethod("run", hit(4, 0)),
                        List.of(hit(4, 1), hit(5, 1)), 0.0),
                Arguments.of("a method without lines", coberturaMethod("run"),
                        List.of(hit(4, 0), hit(5, 1), hit(6, 1)), 2.0 / 3),
                Arguments.of("a branch line is read as a line", coberturaMethod("run", hit(4, 1)),
                        List.of(hit(4, 1), "<line number=\"5\" hits=\"0\" branch=\"true\" "
                                + "condition-coverage=\"50% (1/2)\"/>"), 0.5),
                Arguments.of("a count past the last line is dropped and a huge count is not refused",
                        coberturaMethod("run", hit(4, 3_000_000_000L)),
                        List.of(hit(4, 3_000_000_000L), hit(99, 0), hit(Integer.MAX_VALUE, 0)), 1.0));
    }

    private static Map<String, Double> coverageByRow(ScoringResult result, Path dir) {
        return result.scores().stream().collect(Collectors.toMap(
                score -> score.id().displayName().substring(dir.toString().length()), MethodScore::coverage));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("javascriptLineRows")
    void a_line_count_goes_to_the_innermost_functions_and_the_holder_of_a_start_line(String label, String source,
            String classes, Map<String, Double> expected, @TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/x.js", source).cobertura(classes)
                .scoreCobertura(30.0);

        assertEquals(expected, coverageByRow(result, dir));
    }

    static Stream<Arguments> javascriptLineRows() {
        return Stream.of(
                Arguments.of("a line count reaches every function on the line", "run(() => a(), () => b());\n",
                        coberturaClass("src/x.js", "", hit(1, 1)),
                        Map.of("/src/x.js#$arrow@1:5", 1.0, "/src/x.js#$arrow@1:16", 1.0)),
                Arguments.of("an outer one-line function shares the line with the function it holds",
                        "const f = () => [1].map(x => x);\n",
                        coberturaClass("src/x.js", coberturaMethod("f", hit(1, 1)), hit(1, 1)),
                        Map.of("/src/x.js#f", 1.0, "/src/x.js#f$arrow@1", 1.0)),
                Arguments.of("two methods on one line share the call", "run(() => a(), () => b());\n",
                        coberturaClass("src/x.js", coberturaMethod("(anonymous_0)", hit(1, 1))
                                + coberturaMethod("(anonymous_1)", hit(1, 0)), hit(1, 1)),
                        Map.of("/src/x.js#$arrow@1:5", 1.0, "/src/x.js#$arrow@1:16", 1.0)));
    }

    @Test
    void a_method_whose_only_line_holds_a_closure_shares_the_count_with_the_closure(@TempDir Path dir)
            throws Exception {
        final ScoringResult result = PhpProject.at(dir)
                .file("src/m.php", "<?php\nfunction m() {\n    return fn ($x) => $x;\n}\n")
                .cobertura(coberturaClass("src/m.php", coberturaMethod("m", hit(3, 1)), hit(3, 1)))
                .scoreCobertura(30.0);

        assertEquals(1.0, ScoreRows.row(result, "m").coverage());
        assertEquals(1.0, ScoreRows.row(result, "m$arrow@3").coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("malformedLines")
    @Timeout(5)
    void a_malformed_line_or_class_is_a_read_error_with_its_cause(String label, String classXml, String cause,
            @TempDir Path dir) throws Exception {
        final String report = document(sources(dir.toString()), List.of(classXml));

        assertEquals(cannotRead(dir.resolve("build/cobertura.xml"), cause), refused(dir, report).getMessage());
    }

    static Stream<Arguments> malformedLines() {
        return Stream.of(
                malformed("a number that is not a number", coberturaClass("src/A.php", "", line("x", "1")),
                        "a line has number=\"x\", which is not a line number"),
                malformed("a number past the integers", coberturaClass("src/A.php", "", line("3000000000", "1")),
                        "a line has number=\"3000000000\", which is not a line number"),
                malformed("a class line count that is not a number", coberturaClass("src/A.php", "", line("1", "many")),
                        "a line has hits=\"many\", which is not a count"),
                malformed("a method line count that is not a number",
                        coberturaClass("src/A.php", coberturaMethod("run", line("1", "many"))),
                        "a line has hits=\"many\", which is not a count"),
                malformed("a line without a number", coberturaClass("src/A.php", "", "<line hits=\"1\"/>"),
                        "a line element has no number"),
                malformed("a line without hits", coberturaClass("src/A.php", "", "<line number=\"1\"/>"),
                        "a line element has no hits"),
                malformed("a class without a filename", "<class><methods/><lines/></class>",
                        "a class element has no filename"),
                malformed("a class with an empty filename", coberturaClass("", "", hit(1, 1)),
                        "a class element has no filename"),
                malformed("a negative count", coberturaClass("src/A.php", "", line("1", "-1")),
                        "a line has hits=\"-1\", which is not a count"),
                malformed("a line number below 1", coberturaClass("src/A.php", "", line("0", "1")),
                        "a line has number=\"0\", which is not a line number"),
                malformedConditions("a percent and no counts", "50%"),
                malformedConditions("more covered than total", "(3/2)"),
                malformedConditions("a negative covered count", "(-1/2)"),
                malformedConditions("counts that are letters", "(a/b)"),
                malformedConditions("an empty value", ""),
                malformedConditions("a total of more than 18 digits", "(1/1000000000000000000)"),
                tooManyBranches("a total of 10001 branches", "(0/10001)"),
                tooManyBranches("a total of 18 digits is refused at once, not expanded", "(0/999999999999999999)"));
    }

    private static Arguments tooManyBranches(String label, String value) {
        return malformed(label, coberturaClass("src/A.php", "", branchLine(1, 1, value)),
                "a line has condition-coverage=\"%s\", which counts more than 10000 branches".formatted(value));
    }

    private static Arguments malformedConditions(String label, String value) {
        return malformed(label, coberturaClass("src/A.php", "", branchLine(1, 1, value)),
                ("a line has condition-coverage=\"%s\", which is not \"<percent> (<covered>/<total>)\" with covered "
                        + "at most total").formatted(value));
    }

    private static Arguments malformed(String label, String classXml, String cause) {
        return Arguments.of(label, classXml, cause);
    }

    private static String line(String number, String hits) {
        return "<line number=\"%s\" hits=\"%s\"/>".formatted(number, hits);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("linesOutsideAClass")
    void a_line_outside_a_class_is_a_read_error(String label, String packageXml, @TempDir Path dir)
            throws Exception {
        final String report = "<coverage><sources/><packages>" + packageXml + "</packages></coverage>";

        assertEquals(cannotRead(dir.resolve("build/cobertura.xml"), "a line element is outside a class"),
                refused(dir, report).getMessage());
    }

    static Stream<Arguments> linesOutsideAClass() {
        return Stream.of(
                Arguments.of("lines directly under a package", "<package><lines>" + hit(1, 1) + "</lines></package>"),
                Arguments.of("a method directly under a package", "<package>" + coberturaMethod("m", hit(1, 1))
                        + "</package>"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("externalEntityPlaces")
    void an_external_entity_is_not_read(String label, String sources, String filename, @TempDir Path dir)
            throws Exception {
        final Path secret = Files.writeString(dir.resolve("secret.txt"), "TOP-SECRET-TEXT");
        final String report = PROLOG + "<!DOCTYPE coverage [<!ENTITY xxe SYSTEM \"" + secret.toUri() + "\">]>"
                + "<coverage>" + sources + "<packages><package><classes><class filename=\"" + filename
                + "\"><methods/><lines/></class></classes></package></packages></coverage>";

        final InvalidInput refusal = refused(dir, report);

        assertTrue(refusal.getMessage().startsWith("fast-crap: cannot read "), refusal.getMessage());
        assertFalse(refusal.getMessage().contains("TOP-SECRET-TEXT"));
    }

    static Stream<Arguments> externalEntityPlaces() {
        return Stream.of(
                Arguments.of("in a class filename", "<sources/>", "&xxe;"),
                Arguments.of("in a source", "<sources><source>&xxe;</source></sources>", "src/A.php"));
    }

    @Test
    @Timeout(10)
    void nested_entities_are_not_expanded(@TempDir Path dir) throws Exception {
        final String report = PROLOG + "<!DOCTYPE lolz [<!ENTITY lol \"lollollollollollollollollollol\">"
                + "<!ENTITY lol1 \"&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;&lol;\">"
                + "<!ENTITY lol2 \"&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;&lol1;\">"
                + "<!ENTITY lol3 \"&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;&lol2;\">]>"
                + "<coverage><sources/><packages><package><classes><class filename=\"&lol3;\"><methods/><lines/>"
                + "</class></classes></package></packages></coverage>";

        assertTrue(refused(dir, report).getMessage().startsWith("fast-crap: cannot read "));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("truncatedReports")
    void a_truncated_report_is_a_read_error_with_its_cause(String label, String report, @TempDir Path dir)
            throws Exception {
        final InvalidInput refusal = refused(dir, report);
        final String message = refusal.getMessage();

        assertTrue(message.startsWith("fast-crap: cannot read " + dir.resolve("build/cobertura.xml") + " ("), message);
        assertTrue(message.endsWith(")"), message);
        assertNotNull(refusal.getCause());
    }

    static Stream<Arguments> truncatedReports() {
        return Stream.of(
                Arguments.of("before the root element", PROLOG + "<!-- nothing -->"),
                Arguments.of("before the packages", PROLOG + "<coverage><sources><source>/x</source></sources>"),
                Arguments.of("inside a line", PROLOG + "<coverage><sources/><packages><package><classes>"
                        + "<class filename=\"A.php\"><lines><line number=\"1\""));
    }

    @Test
    void a_report_of_a_byte_order_mark_alone_is_not_a_known_format(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir);
        final Path report = project.writeCoberturaReport("\uFEFF");

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: " + report + " is not a Clover XML, Cobertura XML or Istanbul JSON coverage report",
                refusal.getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lineRows")
    void lines_are_the_class_lines_so_line_scores_as_instruction_does(String label, String method,
            List<String> lines, double expected, @TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", RUN_OF_FOUR_LINES)
                .cobertura(coberturaClass("src/A.php", method, lines.toArray(String[]::new)))
                .coverage(CoverageKind.LINE).scoreCobertura(30.0);

        assertEquals(expected, ScoreRows.row(result, RUN).coverage(), 1e-9);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("branchRows")
    void a_method_is_scored_by_the_branches_its_class_lines_report(String label, List<String> lines,
            double expected, @TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", RUN_OF_FOUR_LINES)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)),
                        lines.toArray(String[]::new))).coverage(CoverageKind.BRANCH).scoreCobertura(30.0);

        assertEquals(expected, ScoreRows.row(result, RUN).coverage(), 1e-9);
    }

    static Stream<Arguments> branchRows() {
        final String noCondition = "<line number=\"5\" hits=\"1\" branch=\"true\"/>";
        final String unmarked = "<line number=\"5\" hits=\"1\" condition-coverage=\"50% (1/2)\"/>";
        final String nested = "<line number=\"5\" hits=\"1\" branch=\"true\" condition-coverage=\"50% (1/2)\">"
                + "<conditions><condition number=\"0\" type=\"jump\" coverage=\"100%\"/></conditions></line>";
        return Stream.of(
                Arguments.of("50% (1/2) is two branches of which one is hit", List.of(branchLine(5, 1, "50% (1/2)")),
                        0.5),
                Arguments.of("two lines add their branches: 4 of 6",
                        List.of(branchLine(5, 1, "(1/2)"), branchLine(6, 1, "(3/4)")), 2.0 / 3),
                Arguments.of("the counts are read, not the percent: (2/3)",
                        List.of(branchLine(5, 1, "66.66666666666667% (2/3)")), 2.0 / 3),
                Arguments.of("the counts are read, not the percent: 0% (1/2) is one of two",
                        List.of(branchLine(5, 1, "0% (1/2)")), 0.5),
                Arguments.of("a line without branch=\"true\" is read too", List.of(unmarked), 0.5),
                Arguments.of("branch=\"true\" without condition-coverage is no branch", List.of(noCondition), 1.0),
                Arguments.of("a total of 10000 branches is read: (5000/10000) is half",
                        List.of(branchLine(5, 1, "(5000/10000)")), 0.5),
                Arguments.of("(0/0) is no branch", List.of(branchLine(5, 1, "100% (0/0)")), 1.0),
                Arguments.of("nested conditions are ignored", List.of(nested), 0.5),
                Arguments.of("a line repeated in one class keeps the higher hits per branch: (1/2) then (2/2)",
                        List.of(branchLine(5, 1, "(1/2)"), branchLine(5, 1, "(2/2)")), 1.0));
    }

    @Test
    void a_method_line_with_conditions_is_no_branch(@TempDir Path dir) throws Exception {
        final ScoringResult result = PhpProject.at(dir).file("src/A.php", RUN_OF_FOUR_LINES)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", branchLine(4, 1, "0% (0/2)")),
                        hit(4, 1))).coverage(CoverageKind.BRANCH).scoreCobertura(30.0);

        assertEquals(1.0, ScoreRows.row(result, RUN).coverage());
    }

    @Test
    void a_line_shared_by_two_one_line_functions_gives_each_its_branches(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/x.js", "run(() => a(), () => b());\n")
                .cobertura(coberturaClass("src/x.js", "", branchLine(1, 1, "33% (1/3)")))
                .coverage(CoverageKind.BRANCH).scoreCobertura(30.0);

        assertEquals(Map.of("/src/x.js#$arrow@1:5", 1.0 / 3, "/src/x.js#$arrow@1:16", 1.0 / 3),
                coverageByRow(result, dir));
    }

    @Test
    void the_javascript_fixture_by_branch(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.coberturaFixtureIn(dir).coverage(CoverageKind.BRANCH);

        final ScoringResult result = project.scoreReports(5.0, project.coberturaReport());

        assertEquals(Map.of("/src/cart.js#Cart.constructor", 1.0, "/src/cart.js#Cart.get count", 0.0,
                "/src/cart.js#Cart.total", 1.0, "/src/cart.js#Cart.total$arrow@13", 1.0,
                "/src/cart.js#Cart.total$arrow@14:34", 1.0, "/src/cart.js#Cart.total$arrow@14:67", 1.0,
                "/src/cart.js#Cart.describe", 0.0, "/src/format.js#formatPrice", 0.5, "/src/format.js#clamp", 0.0),
                coverageByRow(result, dir));
    }
}
