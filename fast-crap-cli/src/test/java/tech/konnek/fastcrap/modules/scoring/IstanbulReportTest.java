package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;

class IstanbulReportTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private static String quote(Object value) throws IOException {
        return JSON.writeValueAsString(value);
    }

    private static String position(int line, int column) {
        return "{\"line\":" + line + ",\"column\":" + column + "}";
    }

    private static String thinEntry(String file, String statementEnd, String extra) throws IOException {
        return quote(file) + ":{\"path\":" + quote(file)
                + ",\"statementMap\":{\"0\":{\"start\":" + position(1, 17) + ",\"end\":" + statementEnd + "}},"
                + "\"s\":{\"0\":1},\"fnMap\":{\"0\":{\"name\":\"one\",\"decl\":{\"start\":" + position(1, 9)
                + ",\"end\":" + position(1, 12) + "},\"loc\":{\"start\":" + position(1, 0) + ",\"end\":"
                + position(1, 28) + "},\"line\":1}},\"f\":{\"0\":1}" + extra + "}";
    }

    private static ScoringResult scored(Path dir, String report) throws Exception {
        return scored(dir, report.getBytes(StandardCharsets.UTF_8));
    }

    private static ScoringResult scored(Path dir, byte[] report) throws Exception {
        return scored(dir, report, CoverageKind.INSTRUCTION);
    }

    private static ScoringResult scored(Path dir, String report, CoverageKind kind) throws Exception {
        return scored(dir, report.getBytes(StandardCharsets.UTF_8), kind);
    }

    private static ScoringResult scored(Path dir, byte[] report, CoverageKind kind) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .coverage(kind);
        project.writeReport(report);
        return project.scoreReports(30.0, project.report());
    }

    private static InvalidInput refused(Path dir, String report) throws Exception {
        return refused(dir, report.getBytes(StandardCharsets.UTF_8));
    }

    private static InvalidInput refused(Path dir, byte[] report) throws Exception {
        final Locale before = Locale.getDefault();
        Locale.setDefault(Locale.ROOT);
        try {
            return assertThrows(InvalidInput.class, () -> scored(dir, report));
        } finally {
            Locale.setDefault(before);
        }
    }

    private static String reportOf(Path dir) {
        return dir.resolve("coverage/coverage-final.json").toString();
    }

    private static String cannotRead(Path dir, String cause) {
        return "fast-crap: cannot read " + reportOf(dir) + " (" + cause + ")";
    }

    private static void assertCannotRead(Path dir, String message) {
        assertTrue(message.startsWith("fast-crap: cannot read " + reportOf(dir) + " ("), message);
        assertTrue(message.endsWith(")"), message);
    }

    private static final String ONE_STATEMENT = "{\"0\":{\"start\":" + position(1, 17) + "}}";

    private static final String ONE_FUNCTION = "{\"0\":{\"decl\":{\"start\":" + position(1, 9) + "}}}";

    private static String entry(Path dir, String statementMap, String s, String fnMap, String f) throws IOException {
        return quote(dir.resolve("src/one.js").toString()) + ":{\"path\":" + quote(dir.resolve("src/one.js").toString())
                + ",\"statementMap\":" + statementMap + ",\"s\":" + s + ",\"fnMap\":" + fnMap + ",\"f\":" + f + "}";
    }

    private static String entry(Path dir, String branchMap, String b) throws IOException {
        final String one = entry(dir, ONE_STATEMENT, "{\"0\":1}", ONE_FUNCTION, "{\"0\":1}");
        return one.substring(0, one.length() - 1) + ",\"branchMap\":" + branchMap + ",\"b\":" + b + "}";
    }

    private static String branchLoc(int line, int column) {
        return "{\"loc\":{\"start\":" + position(line, column) + ",\"end\":" + position(line, column + 1) + "}}";
    }

    @Test
    void one_function_coverage_is_read(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).score(30.0);

        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.js") + "#one").coverage());
    }

    @Test
    void every_function_of_the_fixture_is_a_row_and_there_is_no_warning(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.fixtureIn(dir);
        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(List.of("/src/cart.js#Cart.constructor", "/src/cart.js#Cart.describe",
                "/src/cart.js#Cart.get count", "/src/cart.js#Cart.total", "/src/cart.js#Cart.total$arrow@13",
                "/src/cart.js#Cart.total$arrow@14:34", "/src/cart.js#Cart.total$arrow@14:67",
                "/src/format.js#clamp", "/src/format.js#formatPrice"), result.scores().stream()
                .map(score -> score.id().displayName().substring(dir.toString().length())).sorted().toList());
        assertEquals(List.of(), result.warnings());
    }

    private static final Map<String, Double> JAVASCRIPT_FIXTURE_BY_STATEMENT = Map.of(
            "/src/cart.js#Cart.constructor", 1.0, "/src/cart.js#Cart.describe", 0.0,
            "/src/cart.js#Cart.get count", 0.0, "/src/cart.js#Cart.total", 1.0,
            "/src/cart.js#Cart.total$arrow@13", 1.0, "/src/cart.js#Cart.total$arrow@14:34", 1.0,
            "/src/cart.js#Cart.total$arrow@14:67", 1.0, "/src/format.js#clamp", 0.0,
            "/src/format.js#formatPrice", 4.0 / 6);

    private static final Map<String, Double> JAVASCRIPT_FIXTURE_BY_BRANCH = Map.of(
            "/src/cart.js#Cart.constructor", 1.0, "/src/cart.js#Cart.describe", 0.0,
            "/src/cart.js#Cart.get count", 0.0, "/src/cart.js#Cart.total", 1.0,
            "/src/cart.js#Cart.total$arrow@13", 1.0, "/src/cart.js#Cart.total$arrow@14:34", 1.0,
            "/src/cart.js#Cart.total$arrow@14:67", 1.0, "/src/format.js#clamp", 0.0,
            "/src/format.js#formatPrice", 0.5);

    @ParameterizedTest(name = "{0}")
    @MethodSource("javascriptFixtureRows")
    void the_whole_line_statements_of_a_v8_report_give_each_function_the_lines_it_holds(String label,
            CoverageKind kind, Map<String, Double> expected, @TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.fixtureIn(dir).coverage(kind);

        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(expected, coverageByName(result, dir));
    }

    static Stream<Arguments> javascriptFixtureRows() {
        return Stream.of(
                Arguments.of("by instruction", CoverageKind.INSTRUCTION, JAVASCRIPT_FIXTURE_BY_STATEMENT),
                Arguments.of("by line the statements, as v8 writes one per line", CoverageKind.LINE,
                        JAVASCRIPT_FIXTURE_BY_STATEMENT),
                Arguments.of("by branch: formatPrice runs its body and not its if", CoverageKind.BRANCH,
                        JAVASCRIPT_FIXTURE_BY_BRANCH));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nycFixtureRows")
    void the_nyc_fixture_with_babels_exact_positions_and_shapes(String label, CoverageKind kind,
            Map<String, Double> expected, @TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.nycFixtureIn(dir).coverage(kind);

        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(expected, coverageByName(result, dir));
    }

    static Stream<Arguments> nycFixtureRows() {
        return Stream.of(
                Arguments.of("by instruction: kind runs 2 of its 4 statements", CoverageKind.INSTRUCTION,
                        Map.of("/src/shapes.js#pick", 1.0, "/src/shapes.js#kind", 0.5, "/src/shapes.js#greet", 1.0)),
                Arguments.of("by line: one statement per line, as by instruction", CoverageKind.LINE,
                        Map.of("/src/shapes.js#pick", 1.0, "/src/shapes.js#kind", 0.5, "/src/shapes.js#greet", 1.0)),
                Arguments.of("by branch: pick 5 of 6 arms, kind 1 of 3, greet's default never taken",
                        CoverageKind.BRANCH,
                        Map.of("/src/shapes.js#pick", 5.0 / 6, "/src/shapes.js#kind", 1.0 / 3,
                                "/src/shapes.js#greet", 0.0)));
    }

    @Test
    void the_typescript_fixture_by_branch_leaves_the_class_wide_block_out_of_every_row(@TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.typescriptFixtureIn(dir).coverage(CoverageKind.BRANCH);

        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(Map.ofEntries(Map.entry("/src/cart.ts#Cart.describe", 0.0),
                Map.entry("/src/cart.ts#Cart.total", 1.0 / 3), Map.entry("/src/cart.ts#Cart.total$arrow@34:34", 1.0),
                Map.entry("/src/format.ts#formatPrice", 0.5), Map.entry("/src/cart.ts#Cart.add", 0.5),
                Map.entry("/src/cart.ts#Cart.constructor", 1.0), Map.entry("/src/cart.ts#Cart.get count", 1.0),
                Map.entry("/src/cart.ts#Cart.onClick", 0.0), Map.entry("/src/cart.ts#Cart.total$arrow@33", 1.0),
                Map.entry("/src/cart.ts#Cart.total$arrow@34:75", 1.0), Map.entry("/src/cart.ts#log", 1.0),
                Map.entry("/src/shape.ts#Circle.area", 1.0), Map.entry("/src/shape.ts#Circle.constructor", 1.0),
                Map.entry("/src/shape.ts#Shape.describe", 1.0), Map.entry("/src/shape.ts#first", 1.0)),
                coverageByName(result, dir));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("reactFixtureRows")
    void the_react_fixture_by_line_and_by_branch(String label, CoverageKind kind, Map<String, Double> expected,
            @TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.reactFixtureIn(dir).coverage(kind);

        final ScoringResult result = project.scoreReports(5.0, project.report());

        assertEquals(expected, coverageByName(result, dir));
    }

    static Stream<Arguments> reactFixtureRows() {
        return Stream.of(
                Arguments.of("by line the statements, as v8 writes one per line", CoverageKind.LINE,
                        Map.of("/src/Menu.tsx#Menu", 10.0 / 13, "/src/Menu.tsx#Menu$arrow@11", 0.0,
                                "/src/Menu.tsx#Menu$arrow@16", 0.0, "/src/Menu.tsx#Menu$arrow@19", 0.0,
                                "/src/Badges.jsx#Badges", 1.0, "/src/Badges.jsx#Badges$arrow@4", 1.0,
                                "/src/List.tsx#List", 1.0, "/src/List.tsx#List$arrow@5", 1.0)),
                Arguments.of("by branch: Menu runs its body only; an arrow's own block is the arrow's",
                        CoverageKind.BRANCH,
                        Map.of("/src/Menu.tsx#Menu", 0.2, "/src/Menu.tsx#Menu$arrow@11", 0.0,
                                "/src/Menu.tsx#Menu$arrow@16", 0.0, "/src/Menu.tsx#Menu$arrow@19", 0.0,
                                "/src/Badges.jsx#Badges", 1.0, "/src/Badges.jsx#Badges$arrow@4", 1.0,
                                "/src/List.tsx#List", 1.0, "/src/List.tsx#List$arrow@5", 1.0)));
    }

    @Test
    void a_clover_report_and_an_istanbul_report_are_read_in_one_run(@TempDir Path dir) throws Exception {
        final Path clover = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.stmt(4, 0), PhpProject.method(4, "run", 0)).writeReport();
        final IstanbulProject javascript = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE);

        final ScoringResult result = javascript.scoreReports(30.0, clover, javascript.writeReport());

        assertEquals(0.0, ScoreRows.row(result, "App\\A::run").coverage());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.js") + "#one").coverage());
    }

    @Test
    void the_higher_count_of_a_duplicate_position_wins_and_two_spellings_of_a_path_are_one_file(@TempDir Path dir)
            throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbulNamed(dir + "/./src/one.js", IstanbulProject.stmt(1, 17, 5), IstanbulProject.stmt(1, 17, 0))
                .istanbulNamed(dir + "/src/../src/one.js", IstanbulProject.stmt(1, 17, 0)).score(30.0);

        assertEquals(1, result.scores().size());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.js") + "#one").coverage());
    }

    @Test
    void two_functions_on_one_line_are_told_apart_by_their_statements(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/a.js", "run(() => a(), () => b());\n")
                .istanbul(IstanbulProject.stmt(1, 10, 1), IstanbulProject.stmt(1, 21, 0)).score(30.0);

        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/a.js") + "#$arrow@1:5").coverage());
        assertEquals(0.0, ScoreRows.row(result, dir.resolve("src/a.js") + "#$arrow@1:16").coverage());
    }

    @Test
    void columns_are_one_based(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/a.js", "function a() {}b();\n")
                .istanbul(IstanbulProject.call(1, 9, 0), IstanbulProject.stmt(1, 15, 1)).score(30.0);

        assertEquals(0.0, ScoreRows.row(result, dir.resolve("src/a.js") + "#a").coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("boundaries")
    void a_count_at_the_edge_of_a_function_is_held_by_the_function_istanbul_means(String label, String source,
            List<IstanbulProject.Hit> hits, Map<String, Double> expected, @TempDir Path dir) throws Exception {
        final String file = dir.resolve("src/a.js").toString();

        final ScoringResult result = IstanbulProject.at(dir).file("src/a.js", source).istanbul(hits).score(30.0);

        assertEquals(expected, result.scores().stream().collect(Collectors.toMap(
                score -> score.id().displayName().substring(file.length()), MethodScore::coverage)));
    }

    static Stream<Arguments> boundaries() {
        return Stream.of(
                Arguments.of("a statement on the last token of an arrow is the arrow's", "run(() => 1);\n",
                        List.of(IstanbulProject.call(1, 4, 1), IstanbulProject.stmt(1, 10, 0)),
                        Map.of("#$arrow@1", 0.0)),
                Arguments.of("a statement that starts where an arrow starts is the code around it", "a => a;\n",
                        List.of(IstanbulProject.call(1, 0, 1), IstanbulProject.stmt(1, 0, 0),
                                IstanbulProject.stmt(1, 5, 1)),
                        Map.of("#$arrow@1", 1.0)),
                Arguments.of("a statement in an arrow that ends where its outer arrow ends is the inner one's",
                        "const f = a => b => 1;\n",
                        List.of(IstanbulProject.call(1, 10, 1), IstanbulProject.call(1, 15, 1),
                                IstanbulProject.stmt(1, 15, 1), IstanbulProject.stmt(1, 20, 0)),
                        Map.of("#f", 1.0, "#f$arrow@1", 0.0)));
    }

    @Test
    @Timeout(20)
    void a_minified_bundle_gives_each_arrow_its_own_statements(@TempDir Path dir) throws Exception {
        final int arrows = 2_000;
        final StringBuilder source = new StringBuilder("const ");
        final List<IstanbulProject.Hit> hits = new ArrayList<>();
        for (int i = 0; i < arrows; i++) {
            source.append(i == 0 ? "" : ",").append('f').append(i).append("=()=>");
            hits.add(IstanbulProject.stmt(1, source.length(), i % 2 == 0 ? 1 : 0));
            source.append('"').append("x".repeat(140)).append('"');
        }
        source.append(";\n");
        final String bundle = dir.resolve("src/bundle.js").toString();

        final ScoringResult result = IstanbulProject.at(dir).file("src/bundle.js", source.toString())
                .istanbul(hits).score(30.0);

        assertEquals(arrows, result.scores().size());
        assertEquals(1.0, ScoreRows.row(result, bundle + "#f0").coverage());
        assertEquals(0.0, ScoreRows.row(result, bundle + "#f1").coverage());
        assertEquals(1.0, ScoreRows.row(result, bundle + "#f1998").coverage());
        assertEquals(0.0, ScoreRows.row(result, bundle + "#f1999").coverage());
    }

    @Test
    void a_function_without_statements_is_covered_by_its_call_count(@TempDir Path dir) throws Exception {
        final ScoringResult called = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.call(1, 9, 1)).score(30.0);
        final ScoringResult never = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.call(1, 9, 0)).score(30.0);

        assertEquals(1.0, ScoreRows.row(called, dir.resolve("src/one.js") + "#one").coverage());
        assertEquals(0.0, ScoreRows.row(never, dir.resolve("src/one.js") + "#one").coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("calledOnce")
    void a_function_called_once_is_scored_by_its_statements(String label, List<IstanbulProject.Hit> hits,
            double expected, @TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/a.js", "function f() { a(); b(); }\n")
                .istanbul(hits).score(30.0);

        assertEquals(expected, ScoreRows.row(result, dir.resolve("src/a.js") + "#f").coverage());
    }

    static Stream<Arguments> calledOnce() {
        return Stream.of(
                Arguments.of("no statement run", List.of(IstanbulProject.call(1, 9, 1),
                        IstanbulProject.stmt(1, 15, 0), IstanbulProject.stmt(1, 20, 0)), 0.0),
                Arguments.of("one of two statements run", List.of(IstanbulProject.call(1, 9, 1),
                        IstanbulProject.stmt(1, 15, 1), IstanbulProject.stmt(1, 20, 0)), 0.5));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("declarations")
    void a_call_lands_on_the_function_at_the_declaration_istanbul_writes(String label, String source, int line,
            int column, @TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/a.js", source)
                .istanbul(IstanbulProject.call(line, column, 1)).score(30.0);

        assertEquals(List.of(1.0), result.scores().stream().map(MethodScore::coverage).toList());
    }

    static Stream<Arguments> declarations() {
        return Stream.of(
                Arguments.of("a declaration", "function foo() {}\n", 1, 9),
                Arguments.of("a static async method", "class A {\n  static async reset() {}\n}\n", 2, 15),
                Arguments.of("a getter", "class A {\n  get total() { return 1; }\n}\n", 2, 6),
                Arguments.of("a generator method", "class A {\n  *ids() {}\n}\n", 2, 3),
                Arguments.of("a default export", "export default function () {}\n", 1, 15),
                Arguments.of("an arrow", "run(() => {});\n", 1, 4));
    }

    @Test
    void an_overloaded_functions_call_count_lands_on_its_one_row(@TempDir Path dir) throws Exception {
        final String source = "function f(a: number): number;\nfunction f(a: string): string;\n"
                + "function f(a: any) { return a; }\n";
        final String row = dir.resolve("src/a.ts") + "#f";

        final ScoringResult never = IstanbulProject.at(dir).file("src/a.ts", source)
                .istanbul(IstanbulProject.call(3, 9, 0), IstanbulProject.stmt(3, 21, 0)).score(30.0);
        final ScoringResult called = IstanbulProject.at(dir).file("src/a.ts", source)
                .istanbul(IstanbulProject.call(3, 9, 1), IstanbulProject.stmt(3, 21, 1)).score(30.0);
        final ScoringResult signatureLine = IstanbulProject.at(dir).file("src/a.ts", source)
                .istanbul(IstanbulProject.call(3, 9, 1), IstanbulProject.stmt(1, 0, 0),
                        IstanbulProject.stmt(3, 21, 1)).score(30.0);

        assertEquals(0.0, ScoreRows.row(never, row).coverage());
        assertEquals(1.0, ScoreRows.row(called, row).coverage());
        assertEquals(1.0, ScoreRows.row(signatureLine, row).coverage());
    }

    @Test
    void a_local_type_line_counts_as_a_line_of_the_function(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir)
                .file("src/a.ts", "function f(a: number) {\n  type T = number;\n  return a;\n}\n")
                .istanbul(IstanbulProject.call(1, 9, 1), IstanbulProject.stmt(2, 2, 0),
                        IstanbulProject.stmt(3, 2, 1)).score(30.0);

        assertEquals(0.5, ScoreRows.row(result, dir.resolve("src/a.ts") + "#f").coverage());
    }

    @Test
    void a_decorators_line_is_not_the_methods(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir)
                .file("src/a.ts", "class Cart {\n  @log()\n  total() { return 1; }\n}\n")
                .istanbul(IstanbulProject.call(3, 2, 1), IstanbulProject.stmt(2, 2, 1),
                        IstanbulProject.stmt(3, 12, 0)).score(30.0);

        assertEquals(0.0, ScoreRows.row(result, dir.resolve("src/a.ts") + "#Cart.total").coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("typedDeclarations")
    void a_call_lands_on_the_typescript_function_at_the_declaration_istanbul_writes(String label, String source,
            int line, int column, @TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/a.ts", source)
                .istanbul(IstanbulProject.call(line, column, 1)).score(30.0);

        assertEquals(List.of(1.0), result.scores().stream().map(MethodScore::coverage).toList());
    }

    static Stream<Arguments> typedDeclarations() {
        return Stream.of(
                Arguments.of("a typed declaration", "function foo(a: number): number { return a; }\n", 1, 9),
                Arguments.of("a static async method", "class A {\n  static async reset(): Promise<void> {}\n}\n",
                        2, 15),
                Arguments.of("a getter", "class A {\n  get total(): number { return 1; }\n}\n", 2, 6),
                Arguments.of("a generator method", "class A {\n  *ids() {}\n}\n", 2, 3),
                Arguments.of("a default export", "export default function () {}\n", 1, 15),
                Arguments.of("an arrow", "run((): void => {});\n", 1, 4));
    }

    @Test
    void a_count_above_the_int_range_is_not_refused(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.stmt(1, 17, 3_000_000_000L), IstanbulProject.call(1, 9, 3_000_000_000L))
                .score(30.0);

        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.js") + "#one").coverage());
    }

    @Test
    void keys_the_reader_does_not_use_are_skipped(@TempDir Path dir) throws Exception {
        final Path file = dir.resolve("src/one.js");
        final String extra = ",\"_coverageSchema\":\"1a1c\",\"hash\":\"h\",\"all\":false,"
                + "\"branchMap\":{\"0\":{\"loc\":{\"start\":" + position(1, 0) + ",\"end\":" + position(1, 1)
                + "},\"type\":\"if\",\"locations\":[{\"start\":" + position(1, 0) + ",\"end\":null}],\"line\":1}},"
                + "\"b\":{\"0\":[1,0]},\"inputSourceMap\":{\"version\":3,\"sources\":[\"a.ts\"],"
                + "\"sourcesContent\":[\"" + "x".repeat(1_000_000) + "\"],\"mappings\":\"AAAA\"}";

        final String report = "{" + thinEntry(file.toString(), "{\"line\":1,\"column\":null}", extra) + "}";

        final ScoringResult result = scored(dir, report);

        assertEquals(1.0, ScoreRows.row(result, file + "#one").coverage());
        assertEquals(List.of(), result.warnings());
        assertEquals(0.5, ScoreRows.row(scored(dir, report, CoverageKind.BRANCH), file + "#one").coverage());
    }

    @Test
    void keys_in_any_order_give_the_same_rows(@TempDir Path dir) throws Exception {
        final Path file = dir.resolve("src/one.js");
        final String report = "{" + quote(file.toString()) + ":{\"s\":{\"0\":1},\"f\":{\"0\":1},\"fnMap\":{\"0\":"
                + "{\"decl\":{\"start\":" + position(1, 9) + "}}},\"statementMap\":{\"0\":{\"start\":"
                + position(1, 17) + "}},\"path\":" + quote(file.toString()) + "}}";

        assertEquals(1.0, ScoreRows.row(scored(dir, report), file + "#one").coverage());
    }

    @Test
    void an_entry_without_a_path_is_named_by_its_key(@TempDir Path dir) throws Exception {
        final Path file = dir.resolve("src/one.js");
        final String report = "{" + quote(file.toString()) + ":{\"statementMap\":{\"0\":{\"start\":"
                + position(1, 17) + "}},\"s\":{\"0\":1},\"fnMap\":{},\"f\":{}}}";

        assertEquals(1.0, ScoreRows.row(scored(dir, report), file + "#one").coverage());
    }

    @Test
    void an_empty_object_has_no_functions_to_score(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir);
        project.writeReport("{}");

        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> project.scoreReports(30.0, project.report()));

        assertEquals("fast-crap: no functions to score in " + project.report(), refusal.getMessage());
    }

    @Test
    void a_relative_path_is_resolved_against_the_working_directory() throws Exception {
        final Path dir = Files.createTempDirectory(Path.of("target"), "relative-istanbul");
        final Path file = dir.resolve("src/one.js");
        final IstanbulProject project = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE);
        project.writeReport("{" + thinEntry(file.toString(), position(1, 18), "") + "}");

        assertEquals(1.0, ScoreRows.row(project.scoreReports(30.0, project.report()), file + "#one").coverage());
    }

    @Test
    void a_relative_path_is_resolved_against_the_base_directory(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).base(dir)
                .file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbulNamed("src/one.js", IstanbulProject.THIN_COVERAGE.toArray(IstanbulProject.Hit[]::new));

        assertEquals(1.0, ScoreRows.row(project.score(30.0), "src/one.js#one").coverage());
    }

    @Test
    void a_vue_file_named_in_the_report_is_skipped_with_a_warning(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/App.vue", "<template/>\n")
                .istanbul(IstanbulProject.stmt(1, 1, 1)).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).score(30.0);

        assertEquals(List.of("fast-crap: skipped " + dir.resolve("src/App.vue")
                + " -- not a PHP, JavaScript or TypeScript file"), result.warnings());
        assertEquals(1, result.scores().size());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("foreignPaths")
    void a_path_spelled_for_another_system_does_not_exist_here(String label, String path, String shown,
            @TempDir Path dir) throws Exception {
        final String report = "{" + thinEntry(path, position(1, 18), "") + "}";

        assertEquals("fast-crap: " + reportOf(dir) + " names " + shown + ", which does not exist; give --sources "
                + "<dir> when the tests ran elsewhere", refused(dir, report).getMessage());
    }

    static Stream<Arguments> foreignPaths() {
        return Stream.of(
                Arguments.of("a Windows path", "C:\\r\\src\\a.js", "C:/r/src/a.js"),
                Arguments.of("a file URL", "file:///r/src/a.js", "file:/r/src/a.js"));
    }

    @Test
    void a_nul_in_a_path_is_a_read_error(@TempDir Path dir) throws Exception {
        assertCannotRead(dir, refused(dir, "{" + thinEntry("/r/src/a\u0000.js", position(1, 18), "") + "}")
                .getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("encodings")
    void a_byte_order_mark_does_not_change_the_rows(String label, byte[] bytes, @TempDir Path dir) throws Exception {
        final Path file = dir.resolve("src/one.js");

        assertEquals(1.0, ScoreRows.row(scored(dir, bytes(bytes, thinEntry(file.toString(), position(1, 18), ""))),
                file + "#one").coverage());
    }

    private static byte[] bytes(byte[] prefix, String entry) {
        final String json = "{" + entry + "}";
        final byte[] body = prefix.length == 2 ? json.getBytes(StandardCharsets.UTF_16LE)
                : json.getBytes(StandardCharsets.UTF_8);
        final byte[] all = java.util.Arrays.copyOf(prefix, prefix.length + body.length);
        System.arraycopy(body, 0, all, prefix.length, body.length);
        return all;
    }

    static Stream<Arguments> encodings() {
        return Stream.of(
                Arguments.of("UTF-8", new byte[0]),
                Arguments.of("UTF-8 with a byte order mark", new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}),
                Arguments.of("UTF-16LE with a byte order mark", new byte[] {(byte) 0xFF, (byte) 0xFE}));
    }

    @Test
    void invalid_utf_8_in_a_path_is_a_read_error(@TempDir Path dir) throws Exception {
        final byte[] report = ("{\"/r/a\u00ff.js\":{\"path\":\"/r/a\u00ff.js\",\"statementMap\":{},\"s\":{}}}")
                .getBytes(StandardCharsets.ISO_8859_1);

        assertCannotRead(dir, refused(dir, report).getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("truncatedReports")
    void a_truncated_report_is_a_read_error(String label, String report, @TempDir Path dir) throws Exception {
        assertCannotRead(dir, refused(dir, report).getMessage());
    }

    static Stream<Arguments> truncatedReports() {
        return Stream.of(
                Arguments.of("inside the first entry", "{\"/r/a.js\":{\"path\":\"/r/a.js\",\"statementMap\":{\"0\":"),
                Arguments.of("after the opening brace", "{"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("hostileJson")
    @Timeout(10)
    void json_that_exhausts_the_stack_or_the_number_limit_is_a_read_error(String label, String extra,
            @TempDir Path dir) throws Exception {
        final String report = "{" + thinEntry(dir.resolve("src/one.js").toString(), position(1, 18), extra) + "}";

        assertCannotRead(dir, refused(dir, report).getMessage());
    }

    static Stream<Arguments> hostileJson() {
        return Stream.of(
                Arguments.of("nested 10 000 deep in an unread key", ",\"x\":" + "[".repeat(10_000)
                        + "]".repeat(10_000)),
                Arguments.of("a number of 1 001 digits", ",\"x\":" + "1".repeat(1_001)),
                Arguments.of("a count of 1 001 digits", ",\"s\":{\"0\":" + "1".repeat(1_001) + "}"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("notIstanbul")
    void a_document_that_is_not_an_istanbul_report_is_named_as_such(String label, String report, @TempDir Path dir)
            throws Exception {
        assertEquals("fast-crap: " + reportOf(dir) + " is not a Clover XML, Cobertura XML or Istanbul JSON "
                + "coverage report", refused(dir, report).getMessage());
    }

    static Stream<Arguments> notIstanbul() {
        return Stream.of(
                Arguments.of("a first entry with only statementMap", "{\"/r/a.js\":{\"statementMap\":{}}}"),
                Arguments.of("a first entry with only s", "{\"/r/a.js\":{\"s\":{}}}"),
                Arguments.of("a coverage summary", "{\"total\":{\"lines\":{\"total\":3,\"covered\":2,\"pct\":66.67}},"
                        + "\"/r/a.js\":{\"lines\":{\"total\":3,\"covered\":2,\"pct\":66.67}}}"),
                Arguments.of("an array", "[]"),
                Arguments.of("null", "null"),
                Arguments.of("a string", "\"x\""),
                Arguments.of("an lcov.info", "TN:\nSF:/r/a.js\nFN:1,one\nFNDA:1,one\nend_of_record\n"));
    }

    @Test
    void a_later_entry_without_a_statement_map_is_a_read_error(@TempDir Path dir) throws Exception {
        final String report = "{" + thinEntry(dir.resolve("src/one.js").toString(), position(1, 18), "")
                + ",\"/r/b.js\":{\"path\":\"/r/b.js\",\"s\":{}}}";

        assertCannotRead(dir, refused(dir, report).getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("malformedRows")
    void a_malformed_row_is_a_read_error_with_its_cause(String label, String statementMap, String s, String fnMap,
            String f, String cause, @TempDir Path dir) throws Exception {
        assertEquals(cannotRead(dir, cause), refused(dir, "{" + entry(dir, statementMap, s, fnMap, f) + "}")
                .getMessage());
    }

    static Stream<Arguments> malformedRows() {
        final String notCount = " is not a whole number of at least 0";
        return Stream.of(
                Arguments.of("an s count as a string", ONE_STATEMENT, "{\"0\":\"5\"}", ONE_FUNCTION, "{\"0\":1}",
                        "s 0" + notCount),
                Arguments.of("an s count with a fraction", ONE_STATEMENT, "{\"0\":1.5}", ONE_FUNCTION, "{\"0\":1}",
                        "s 0" + notCount),
                Arguments.of("a negative s count", ONE_STATEMENT, "{\"0\":-1}", ONE_FUNCTION, "{\"0\":1}",
                        "s 0" + notCount),
                Arguments.of("an s count of null", ONE_STATEMENT, "{\"0\":null}", ONE_FUNCTION, "{\"0\":1}",
                        "s 0" + notCount),
                Arguments.of("an f count that is not a number", ONE_STATEMENT, "{\"0\":1}", ONE_FUNCTION,
                        "{\"0\":\"x\"}", "f 0" + notCount),
                Arguments.of("an fnMap entry without decl", ONE_STATEMENT, "{\"0\":1}", "{\"0\":{\"name\":\"x\"}}",
                        "{\"0\":1}", "fnMap 0 has no decl"),
                Arguments.of("a statementMap entry without start", "{\"0\":{\"end\":" + position(1, 18) + "}}",
                        "{\"0\":1}", ONE_FUNCTION, "{\"0\":1}", "statementMap 0 has no start"),
                Arguments.of("an s key without a statementMap entry", ONE_STATEMENT, "{\"0\":1,\"1\":1}",
                        ONE_FUNCTION, "{\"0\":1}", "s 1 has no statementMap entry"),
                Arguments.of("a statementMap key without an s count", ONE_STATEMENT, "{}", ONE_FUNCTION,
                        "{\"0\":1}", "statementMap 0 has no s count"),
                Arguments.of("an f key without an fnMap entry", ONE_STATEMENT, "{\"0\":1}", ONE_FUNCTION,
                        "{\"0\":1,\"1\":1}", "f 1 has no fnMap entry"),
                Arguments.of("an fnMap key without an f count", ONE_STATEMENT, "{\"0\":1}", ONE_FUNCTION, "{}",
                        "fnMap 0 has no f count"),
                Arguments.of("a key repeated in s", ONE_STATEMENT, "{\"0\":1,\"0\":1}", ONE_FUNCTION, "{\"0\":1}",
                        "s repeats the key 0"),
                Arguments.of("a key repeated in statementMap", "{\"0\":{\"start\":" + position(1, 17)
                        + "},\"0\":{\"start\":" + position(1, 17) + "}}", "{\"0\":1}", ONE_FUNCTION, "{\"0\":1}",
                        "statementMap repeats the key 0"));
    }

    @Test
    void a_key_repeated_in_an_entry_or_at_the_top_is_a_read_error(@TempDir Path dir) throws Exception {
        final String one = entry(dir, ONE_STATEMENT, "{\"0\":1}", ONE_FUNCTION, "{\"0\":1}");
        final String repeatedInEntry = "{" + one.substring(0, one.length() - 1) + ",\"path\":\"x\"}}";
        final String repeatedAtTop = "{" + one + "," + one + "}";

        assertEquals(cannotRead(dir, "an entry repeats the key path"), refused(dir, repeatedInEntry).getMessage());
        assertEquals(cannotRead(dir, "the report repeats the key " + dir.resolve("src/one.js")),
                refused(dir, repeatedAtTop).getMessage());
    }

    @Test
    @Tag("heap")
    @Timeout(30)
    void a_50_mb_report_naming_2000_files_is_read_within_a_small_heap(@TempDir Path dir) throws Exception {
        final int files = 2_000;
        final String padding = "x".repeat(25_000);
        final IstanbulProject project = IstanbulProject.at(dir);
        Files.createDirectories(project.report().getParent());
        try (Writer out = Files.newBufferedWriter(project.report(), StandardCharsets.UTF_8)) {
            out.write("{");
            for (int i = 0; i < files; i++) {
                final Path file = dir.resolve("src/f" + i + ".js");
                project.file("src/f" + i + ".js", "function f" + i + "() {}\n");
                out.write((i == 0 ? "" : ",") + quote(file.toString()) + ":{\"path\":" + quote(file.toString())
                        + ",\"statementMap\":{},\"s\":{},\"fnMap\":{\"0\":{\"decl\":{\"start\":" + position(1, 9)
                        + "}}},\"f\":{\"0\":1},\"inputSourceMap\":{\"sourcesContent\":[\"" + padding + "\"]}}");
            }
            out.write("}");
        }

        final ScoringResult result = project.scoreReports(30.0, project.report());

        assertEquals(files, result.scores().size());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/f1999.js") + "#f1999").coverage());
    }

    @Test
    void content_after_the_top_level_object_is_a_read_error(@TempDir Path dir) throws Exception {
        final String one = thinEntry(dir.resolve("src/one.js").toString(), position(1, 18), "");

        assertCannotRead(dir, refused(dir, "{" + one + "} {}").getMessage());
    }

    private static Map<String, Double> coverageByName(ScoringResult result, Path file) {
        return result.scores().stream().collect(Collectors.toMap(
                score -> score.id().displayName().substring(file.toString().length()), MethodScore::coverage));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lineRows")
    void lines_are_taken_by_position_and_then_collapsed(String label, String source,
            List<IstanbulProject.Hit> hits, Map<String, Double> expected, @TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/a.js", source).istanbul(hits)
                .coverage(CoverageKind.LINE).score(30.0);

        assertEquals(expected, coverageByName(result, dir.resolve("src/a.js")));
    }

    static Stream<Arguments> lineRows() {
        return Stream.of(
                Arguments.of("two arrows on one line each take their own statements",
                        "const f = () => a; const g = () => b;\n",
                        List.of(IstanbulProject.call(1, 10, 1), IstanbulProject.call(1, 29, 1),
                                IstanbulProject.stmt(1, 0, 1), IstanbulProject.stmt(1, 16, 1),
                                IstanbulProject.stmt(1, 19, 1), IstanbulProject.stmt(1, 35, 0)),
                        Map.of("#f", 1.0, "#g", 0.0)),
                Arguments.of("an arrow nested on its outer function's line takes only its own statements",
                        "function outer() { return () => a(); }\n",
                        List.of(IstanbulProject.call(1, 9, 1), IstanbulProject.call(1, 26, 1),
                                IstanbulProject.stmt(1, 19, 1), IstanbulProject.stmt(1, 32, 0)),
                        Map.of("#outer", 1.0, "#outer$arrow@1", 0.0)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("branchRows")
    void branches_are_held_by_the_function_that_holds_their_construct(String label, String source,
            List<IstanbulProject.Hit> hits, Map<String, Double> expected, @TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/a.js", source).istanbul(hits)
                .coverage(CoverageKind.BRANCH).score(30.0);

        assertEquals(expected, coverageByName(result, dir.resolve("src/a.js")));
    }

    static Stream<Arguments> branchRows() {
        return Stream.of(
                Arguments.of("a branch exactly at an arrow's start is the arrow's, like its call",
                        "function f(x) {\n  run(() => x ? 1 : 2);\n  return x ? 3 : 4;\n}\n",
                        List.of(IstanbulProject.call(1, 9, 1), IstanbulProject.call(2, 6, 1),
                                IstanbulProject.branch(2, 6, 1L), IstanbulProject.branch(2, 12, 0L),
                                IstanbulProject.branch(3, 9, 1L)),
                        Map.of("#f", 1.0, "#f$arrow@2", 0.5)),
                Arguments.of("two constructs starting at one position stay two sets of arms",
                        "function f(a, b) { return a || b ? 1 : 2; }\n",
                        List.of(IstanbulProject.call(1, 9, 1), IstanbulProject.branch(1, 26, 1L, 1L),
                                IstanbulProject.branch(1, 26, 1L, 0L)),
                        Map.of("#f", 0.75)),
                Arguments.of("a switch of three cases is three arms",
                        "function f(a) {\n  switch (a) {\n    case 1: return 1;\n    case 2: return 2;\n"
                                + "    default: return 3;\n  }\n}\n",
                        List.of(IstanbulProject.call(1, 9, 1), IstanbulProject.branch(2, 2, 1L, 0L, 0L)),
                        Map.of("#f", 1.0 / 3)));
    }

    @Test
    void a_default_argument_is_a_branch_the_complexity_does_not_count(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/a.js", "function f(a = 1) { return a; }\n")
                .istanbul(IstanbulProject.call(1, 9, 1), IstanbulProject.stmt(1, 20, 1),
                        IstanbulProject.branch(1, 15, 0L));
        final String row = dir.resolve("src/a.js") + "#f";

        final MethodScore byBranch = ScoreRows.row(project.coverage(CoverageKind.BRANCH).score(30.0), row);
        final MethodScore byInstruction = ScoreRows.row(project.coverage(CoverageKind.INSTRUCTION).score(30.0), row);

        assertEquals(0.0, byBranch.coverage());
        assertEquals(1.0, byInstruction.coverage());
        assertEquals(1, byInstruction.complexity());
    }

    @Test
    void an_implicit_else_without_a_position_is_one_more_arm_held_at_the_construct(@TempDir Path dir)
            throws Exception {
        final String implicitElse = "{\"loc\":{\"start\":" + position(1, 17) + ",\"end\":" + position(1, 27)
                + "},\"type\":\"if\",\"locations\":[{\"start\":" + position(1, 17) + ",\"end\":" + position(1, 27)
                + "},{\"start\":{},\"end\":{}}],\"line\":1}";

        final ScoringResult result = scored(dir, "{" + entry(dir, "{\"0\":" + implicitElse + "}", "{\"0\":[1,0]}")
                + "}", CoverageKind.BRANCH);

        assertEquals(0.5, ScoreRows.row(result, dir.resolve("src/one.js") + "#one").coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("malformedBranches")
    void a_malformed_branch_is_a_read_error_with_its_cause(String label, String branchMap, String b, String cause,
            @TempDir Path dir) throws Exception {
        assertEquals(cannotRead(dir, cause), refused(dir, "{" + entry(dir, branchMap, b) + "}").getMessage());
    }

    static Stream<Arguments> malformedBranches() {
        final String notCount = "b 3[1] is not a whole number of at least 0";
        final String three = "{\"3\":" + branchLoc(1, 17) + "}";
        return Stream.of(
                Arguments.of("a negative arm count", three, "{\"3\":[1,-1]}", notCount),
                Arguments.of("an arm count with a fraction", three, "{\"3\":[1,1.5]}", notCount),
                Arguments.of("an arm count as a string", three, "{\"3\":[1,\"1\"]}", notCount),
                Arguments.of("an arm count of null", three, "{\"3\":[1,null]}", notCount),
                Arguments.of("a b entry that is not a list", three, "{\"3\":1}", "b 3 is not a list"),
                Arguments.of("a key repeated in b", "{\"0\":" + branchLoc(1, 17) + "}", "{\"0\":[1],\"0\":[1]}",
                        "b repeats the key 0"),
                Arguments.of("a b key without a branchMap entry", "{}", "{\"3\":[1]}",
                        "b 3 has no branchMap entry"),
                Arguments.of("a branchMap key without a b count", three, "{}", "branchMap 3 has no b count"),
                Arguments.of("a branchMap entry without loc", "{\"0\":{\"type\":\"if\"}}", "{\"0\":[1]}",
                        "branchMap 0 has no loc"));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"b", "branchMap"})
    void a_branch_key_repeated_in_an_entry_is_a_read_error(String key, @TempDir Path dir) throws Exception {
        final String one = entry(dir, "{}", "{}");
        final String repeated = "{" + one.substring(0, one.length() - 1) + ",\"" + key + "\":{}}}";

        assertEquals(cannotRead(dir, "an entry repeats the key " + key), refused(dir, repeated).getMessage());
    }

    @Test
    void an_arm_list_that_is_empty_is_no_branch_and_no_error(@TempDir Path dir) throws Exception {
        final ScoringResult result = scored(dir, "{" + entry(dir, "{\"3\":" + branchLoc(1, 17) + "}",
                "{\"3\":[]}") + "}", CoverageKind.BRANCH);

        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.js") + "#one").coverage());
    }

    @Test
    void an_entry_with_neither_branchMap_nor_b_has_no_branches_and_is_no_error(@TempDir Path dir)
            throws Exception {
        final String report = "{" + thinEntry(dir.resolve("src/one.js").toString(), position(1, 18), "") + "}";

        final ScoringResult result = scored(dir, report, CoverageKind.BRANCH);

        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.js") + "#one").coverage());
    }
}
