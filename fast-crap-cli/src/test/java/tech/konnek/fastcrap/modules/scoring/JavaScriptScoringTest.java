package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;
import static tech.konnek.fastcrap.modules.scoring.JavaScriptProjects.*;

class JavaScriptScoringTest {

    @Test
    void two_functions_in_two_files_are_parsed(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir)
                .file("src/one.js", IstanbulProject.THIN_SOURCE).istanbul(IstanbulProject.THIN_COVERAGE)
                .file("src/two.js", "function two() { return 2; }\n").istanbul(IstanbulProject.THIN_COVERAGE);

        assertEquals(Map.of(dir.resolve("src/one.js") + "#one", 1, dir.resolve("src/two.js") + "#two", 1),
                project.score(30.0).scores().stream()
                        .collect(Collectors.toMap(score -> score.id().displayName(), MethodScore::complexity)));
    }

    @Test
    void a_jsx_file_is_read(@TempDir Path dir) throws Exception {
        final ScoringResult result = IstanbulProject.at(dir).file("src/one.jsx", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).score(30.0);

        assertEquals(1, result.scores().size());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.jsx") + "#one").coverage());
    }

    @Test
    void two_components_in_two_jsx_files_are_parsed(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir)
                .file("src/one.jsx", "function One() { return <div/>; }\n").istanbul(IstanbulProject.THIN_COVERAGE)
                .file("src/two.jsx", "function Two() { return <div/>; }\n").istanbul(IstanbulProject.THIN_COVERAGE);

        assertEquals(Map.of(dir.resolve("src/one.jsx") + "#One", 1, dir.resolve("src/two.jsx") + "#Two", 1),
                project.score(30.0).scores().stream()
                        .collect(Collectors.toMap(score -> score.id().displayName(), MethodScore::complexity)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("comparisons")
    void a_comparison_stays_a_comparison(String label, String statement, int expected, @TempDir Path dir)
            throws Exception {
        assertEquals(Map.of("#f", expected), complexities(dir, js(
                "function f(a, b, c, d, from, to, of, n, x, as, async, let) {", statement, "}")));
    }

    static Stream<Arguments> comparisons() {
        return Stream.of(
                Arguments.of("a name and a number", "return a < b;", 1),
                Arguments.of("no space after the sign", "x = a <b ? c : d;", 2),
                Arguments.of("two comparisons in a condition", "if (a < b && c > d) {}", 3),
                Arguments.of("a name that is a keyword elsewhere: from", "while (from < to) {}", 2),
                Arguments.of("a name that is a keyword elsewhere: of", "if (of < n) {}", 2),
                Arguments.of("a name that is a keyword elsewhere: as", "if (as < 3) {}", 2),
                Arguments.of("a name that is a keyword elsewhere: async", "while (async < n) {}", 2),
                Arguments.of("a name that is a keyword in strict code only: let", "if (let < 2) {}", 2),
                Arguments.of("a binary literal", "return 0b1 < x;", 1),
                Arguments.of("a BigInt", "return 10n < x;", 1),
                Arguments.of("a template", "return `a` < b;", 1));
    }

    @Test
    void an_html_comment_stays_a_comment(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("#f", 1, "#g", 1), complexities(dir, js(
                "function f() { return 1; }",
                "<!-- c -->",
                "function g() { return 2; }")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("jsxSyntax")
    void jsx_syntax_parses(String label, String[] body, Map<String, Integer> expected, @TempDir Path dir)
            throws Exception {
        final String[] lines = Stream.concat(Stream.concat(Stream.of("function f(a, b, h, k, xs) {"), Stream.of(body)),
                Stream.of("}")).toArray(String[]::new);

        assertEquals(expected, complexities(dir, "src/a.jsx", js(lines)));
    }

    static Stream<Arguments> jsxSyntax() {
        return Stream.concat(JsxFamilies.families(), Stream.of(
                JsxFamilies.jsx("a closing tag is no regex", JsxFamilies.F,
                        "const r = <b>x</b>; const d = a / b / c;",
                        "const e = <X a={b}/> / 2 / 3;",
                        "const g = <X {...a} /> / 2 / 3;"),
                JsxFamilies.jsx("mismatched tags", JsxFamilies.F, "const a = <a></b>;")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tech.konnek.fastcrap.modules.scoring.JsxFamilies#componentNames")
    void components_are_named_like_functions(String label, String source, Map<String, Integer> expected,
            @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, "src/a.jsx", source));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tech.konnek.fastcrap.modules.scoring.JsxFamilies#complexity")
    void jsx_adds_nothing_and_its_expressions_count_as_usual(String label, String[] body,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        final String[] lines = Stream.concat(Stream.concat(Stream.of("function f(a, b, xs) {"), Stream.of(body)),
                Stream.of("}")).toArray(String[]::new);

        assertEquals(expected, complexities(dir, "src/a.jsx", js(lines)));
    }

    private static ScoringResult scoreBeside(Path dir, String file, String source) throws Exception {
        return IstanbulProject.at(dir).file("src/one.jsx", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).file(file, source).istanbul().score(30.0);
    }

    private static String notParsedWarning(Path dir, String file, String position, String reason) {
        return "fast-crap: cannot parse " + dir.resolve(file) + ":" + position + " (" + reason
                + "); scored as 10 x the threshold -- exclude it with --exclude";
    }

    @Test
    void a_jsx_syntax_error_is_one_row_and_the_other_files_are_scored(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/broken.jsx", js("function f() { return <div>; }"));

        final MethodScore broken = ScoreRows.row(result, dir.resolve("src/broken.jsx") + " (not parsed)");
        assertEquals(0, broken.complexity());
        assertEquals(0.0, broken.coverage());
        assertEquals(300.0, broken.crap());
        assertEquals(List.of(notParsedWarning(dir, "src/broken.jsx", "1:30", "token recognition error at: '}'")),
                result.warnings());
        assertEquals(2, result.scores().size());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.jsx") + "#one").coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tech.konnek.fastcrap.modules.scoring.JsxFamilies#malformed")
    void malformed_jsx_is_one_not_parsed_row(String label, String source, String position, String reason,
            String reasonInTypeScript, @TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/broken.jsx", source);

        assertEquals(List.of(notParsedWarning(dir, "src/broken.jsx", position, reason)), result.warnings());
        assertEquals(0, ScoreRows.row(result, dir.resolve("src/broken.jsx") + " (not parsed)").complexity());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.jsx") + "#one").coverage());
    }

    @Test
    void five_hundred_nested_jsx_elements_parse(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/deep.jsx", JsxFamilies.nestedElements(500));

        assertEquals(List.of(), result.warnings());
        assertEquals(1, result.scores().size());
        assertEquals(1, ScoreRows.row(result, dir.resolve("src/one.jsx") + "#one").complexity());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tech.konnek.fastcrap.modules.scoring.JsxFamilies#tooDeep")
    void jsx_nested_more_than_five_hundred_levels_is_one_not_parsed_row(String label, String source,
            String position, @TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/deep.jsx", source);

        assertEquals(List.of(notParsedWarning(dir, "src/deep.jsx", position, "nested more than 500 levels deep")),
                result.warnings());
        assertEquals(1, ScoreRows.row(result, dir.resolve("src/one.jsx") + "#one").complexity());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.jsx") + "#one").coverage());
    }

    private static final int LARGE_JSX_FILE_BOUND_MS = 700;

    @Test
    void a_large_jsx_file_lexes_in_linear_time(@TempDir Path dir) throws Exception {
        complexities(dir.resolve("warm"), "src/a.jsx", JsxFamilies.componentBlock(0));
        final String source = IntStream.range(0, JsxFamilies.COMPONENT_BLOCKS).mapToObj(JsxFamilies::componentBlock)
                .collect(Collectors.joining());

        final Map<String, Integer> rows = assertTimeout(Duration.ofMillis(LARGE_JSX_FILE_BOUND_MS),
                () -> complexities(dir, "src/b.jsx", source));

        assertEquals(JsxFamilies.COMPONENT_BLOCKS * JsxFamilies.FUNCTIONS_PER_COMPONENT_BLOCK, rows.size());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"src/a.js", "src/a.mjs", "src/a.cjs"})
    void jsx_is_read_in_every_javascript_extension(String file, @TempDir Path dir) throws Exception {
        assertEquals(Map.of("#A", 1), complexities(dir, file, js("const A = () => <div/>;")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("names")
    void functions_are_named_like_function_name_in_javascript(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, source));
    }

    static Stream<Arguments> names() {
        return Stream.of(
                Arguments.of("a function declaration and a class method", js(
                        "function formatPrice(p) { return p; }",
                        "class Cart { total() { return 1; } }"),
                        Map.of("#formatPrice", 1, "#Cart.total", 1)),
                Arguments.of("a constructor is a row of its own", js(
                        "class Cart { constructor() { this.a = 1; } }"),
                        Map.of("#Cart.constructor", 1)),
                Arguments.of("an arrow assigned to a variable takes its name", js(
                        "const formatPrice = (p) => p.toFixed(2);"),
                        Map.of("#formatPrice", 1)),
                Arguments.of("a getter and a setter", js(
                        "class Cart {",
                        "    get total() { return 1; }",
                        "    set total(v) { this.v = v; }",
                        "}"),
                        Map.of("#Cart.get total", 1, "#Cart.set total", 1)),
                Arguments.of("an object literal method", js(
                        "const api = { load() { return 1; } };"),
                        Map.of("#load", 1)),
                Arguments.of("a class field holding an arrow", js(
                        "class Cart { handle = () => { return 1; }; }"),
                        Map.of("#Cart.handle", 1)),
                Arguments.of("a method of a class expression", js(
                        "const Box = class { open() { return 1; } };"),
                        Map.of("#Box.open", 1)),
                Arguments.of("a private method", js(
                        "class Cart { #x() { return 1; } }"),
                        Map.of("#Cart.#x", 1)),
                Arguments.of("a computed method key keeps its raw text", js(
                        "class Cart { [Symbol.iterator]() { return 1; } }"),
                        Map.of("#Cart.[Symbol.iterator]", 1)),
                Arguments.of("a named function expression keeps its own name and its callbacks stay unnamed", js(
                        "const f = function g() { return xs.map((x) => x); };"),
                        Map.of("#g", 1, "#g$arrow@1", 1)),
                Arguments.of("an object literal property holding a function takes its key, quotes dropped", js(
                        "const o = { total: () => 1, 'a-b': () => 2, \"c\": function () { return 3; } };"),
                        Map.of("#total", 1, "#a-b", 1, "#c", 1)),
                Arguments.of("a getter and a setter of an object literal", js(
                        "const o = { get total() { return 1; }, set total(v) { this.v = v; } };"),
                        Map.of("#get total", 1, "#set total", 1)),
                Arguments.of("a named class expression takes its own name", js(
                        "const Box = class Named { open() { return 1; } };"),
                        Map.of("#Named.open", 1)),
                Arguments.of("an anonymous default export", js(
                        "export default function () { return 1; }"),
                        Map.of("#default", 1)),
                Arguments.of("a function declared inside a function", js(
                        "function outer() {",
                        "    function inner() { return 1; }",
                        "    return inner;",
                        "}"),
                        Map.of("#outer", 1, "#outer.inner", 1)),
                Arguments.of("a generator function and a generator method", js(
                        "function* ids() { yield 1; }",
                        "class Cart { *ids() { yield 1; } }"),
                        Map.of("#ids", 1, "#Cart.ids", 1)),
                Arguments.of("an async function and an async method", js(
                        "async function load() { return 1; }",
                        "class Cart { async load() { return 1; } }"),
                        Map.of("#load", 1, "#Cart.load", 1)),
                Arguments.of("a static method", js(
                        "class Cart { static create() { return 1; } }"),
                        Map.of("#Cart.create", 1)),
                Arguments.of("an unnamed arrow callback is a row of its own and does not raise its parent", js(
                        "class Cart {",
                        "    total(items) {",
                        "        return items.map((x) => x.price);",
                        "    }",
                        "}"),
                        Map.of("#Cart.total", 1, "#Cart.total$arrow@3", 1)),
                Arguments.of("an arrow as a default parameter is a row of its own and does not raise its function", js(
                        "function f(cb = () => a ? 1 : 2) { return cb(); }"),
                        Map.of("#f", 1, "#f$arrow@1", 2)),
                Arguments.of("a function as a destructuring default is named after its binding", js(
                        "const { g = function () { return 1; } } = o;"),
                        Map.of("#g", 1)),
                Arguments.of("an arrow as an array-pattern default is named after its binding", js(
                        "const [h = () => 1] = a;"),
                        Map.of("#h", 1)),
                Arguments.of("an unnamed function expression", js(
                        "class Cart {",
                        "    total(items) {",
                        "        return items.map(function (x) { return x; });",
                        "    }",
                        "}"),
                        Map.of("#Cart.total", 1, "#Cart.total$function@3", 1)),
                Arguments.of("an async arrow passed as an argument", js(
                        "run(async () => { return 1; });"),
                        Map.of("#$arrow@1", 1)),
                Arguments.of("an arrow inside an arrow", js(
                        "class Cart {",
                        "    total(items) {",
                        "        return items.map((x) =>",
                        "            x.map((y) => y));",
                        "    }",
                        "}"),
                        Map.of("#Cart.total", 1, "#Cart.total$arrow@3", 1, "#Cart.total$arrow@3$arrow@4", 1)),
                Arguments.of("an unnamed arrow and function expression at file level", js(
                        "run(() => 1);",
                        "run(function () { return 1; });"),
                        Map.of("#$arrow@1", 1, "#$function@2", 1)),
                Arguments.of("two arrows on one line are told apart by column", js(
                        "run(() => 1, () => 2);"),
                        Map.of("#$arrow@1:5", 1, "#$arrow@1:14", 1)),
                Arguments.of("class field initializers and static blocks are not functions", js(
                        "class A {",
                        "    static { if (a) { b(); } }",
                        "    x = a ? 1 : 2;",
                        "    m() { return 1; }",
                        "}"),
                        Map.of("#A.m", 1)),
                Arguments.of("class field initializers and static blocks do not raise the enclosing function", js(
                        "function f() {",
                        "    class A {",
                        "        static { if (a) { b(); } }",
                        "        x = a ? 1 : 2;",
                        "    }",
                        "    return A;",
                        "}"),
                        Map.of("#f", 1)),
                Arguments.of("a function in a static block is a row under the class", js(
                        "class A { static { run(() => 1); } }"),
                        Map.of("#A.static$arrow@1", 1)));
    }

    @Test
    void modern_syntax_parses(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("#Counter.#inc", 1, "#Counter.get value", 1, "#f", 1), complexities(dir, js(
                "#!/usr/bin/env node",
                "const big = 1_000_000;",
                "const meta = import.meta.url;",
                "const data = await fetch(meta);",
                "class Counter {",
                "    #count = 0;",
                "    #inc() { this.#count++; return this.#count; }",
                "    get value() { return this.#count; }",
                "}",
                "const half = big / 2 / 1;",
                "const found = /ab+c/gi.test('abc');",
                "export function f() { return half; }")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("syntaxFromRealCode")
    void syntax_found_in_real_code_parses(String label, String source, Map<String, Integer> expected,
            @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, source));
    }

    static Stream<Arguments> syntaxFromRealCode() {
        return Stream.of(
                Arguments.of("a trailing comma after the last parameter", js(
                        "function f(",
                        "  a,",
                        "  b,",
                        ") { return a; }"), PARSED),
                Arguments.of("a number with a trailing dot", js(
                        "const t = 0.;",
                        "function f(a) { return a.mul( 2. ).sub( 1. ); }"), PARSED),
                Arguments.of("an escaped backtick in a template", js(
                        "function f(y) { return `\\`x\\` is ${y}`; }"), PARSED),
                Arguments.of("an escaped dollar brace in a template", js(
                        "function f(a) { return `\\${${a}}`; }"), PARSED),
                Arguments.of("an escaped backtick in a template inside new in a returned arrow", js(
                        "function f(parser) {",
                        "  return (expr) => parser.add(new W(`\\`webpackIgnore\\` expected: ${String(expr)}.`, "
                                + "parser.loc(expr)));",
                        "}"), Map.of("#f", 1, "#f$arrow@2", 1)),
                Arguments.of("an escaped backtick in a template argument of new on its own line", js(
                        "function f(name) {",
                        "  const e = new W(",
                        "    `A worker with \\`type: \"classic\"\\` can't load \"${name}\"; keep it whole.`",
                        "  );",
                        "}"), PARSED),
                Arguments.of("an escaped backtick beside an expression holding a comment and parentheses", js(
                        "function f(log, name, args) {",
                        "  log.info(",
                        "    `${name} uses internals (\\`this.${",
                        "      /** @type {string} */ (args[0])",
                        "    }\\`). The build works.`",
                        "  );",
                        "}"), PARSED),
                Arguments.of("an escaped backtick around an expression in an arrow template", js(
                        "function f(missing) {",
                        "  return missing.map(",
                        "    (m) => `Compiler dependency \\`${m}\\` not found.`",
                        "  );",
                        "}"), Map.of("#f", 1, "#f$arrow@3", 1)),
                Arguments.of("an escaped backtick in a template on several lines in a conditional argument", js(
                        "function f(src, flag) {",
                        "  return new Function(",
                        "    \"a\",",
                        "    flag",
                        "      ? `// a long object of \\`toEstreeObject\\` that was never read",
                        "// a plugin's \\`delete\\` replaces a child's accessor`",
                        "      : \"\",",
                        "    src",
                        "  );",
                        "}"), Map.of("#f", 2)),
                Arguments.of("an escaped backtick in a template thrown in an async arrow", js(
                        "async function f(names) {",
                        "  await Promise.all(names.map(async (name) => {",
                        "    throw new Error(`\"${name}\" cannot be used with the \\`--plugin\\` option`);",
                        "  }));",
                        "}"), Map.of("#f", 1, "#f$arrow@2", 1)));
    }

    @Test
    void a_line_separator_inside_a_string_literal_does_not_stop_the_parse(@TempDir Path dir) throws Exception {
        final char separator = (char) 0x2028;

        assertEquals(Map.of("#f", 1), complexities(dir, js(
                "const s = \"a" + separator + "b\";",
                "function f() { return s; }")));
    }

    @Test
    void a_file_with_a_syntax_error_is_one_row_and_the_other_files_are_scored(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBrokenBesideAGoodFile(dir, 30.0);

        final MethodScore broken = ScoreRows.row(result, dir.resolve("src/broken.js") + " (not parsed)");
        assertEquals(0, broken.complexity());
        assertEquals(0.0, broken.coverage());
        assertEquals(300.0, broken.crap());
        assertEquals(10.0, broken.crapLoad());
        assertEquals(dir.resolve("src/broken.js").toString(), broken.id().file());
        assertEquals(2, result.scores().size());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.js") + "#one").coverage());
    }

    @Test
    void the_warning_names_the_position_of_the_first_error(@TempDir Path dir) throws Exception {
        assertEquals(List.of("fast-crap: cannot parse " + dir.resolve("src/broken.js") + ":2:16 ("
                + "no viable alternative at input '2'"
                + "); scored as 10 x the threshold -- exclude it with --exclude"),
                scoreBrokenBesideAGoodFile(dir, 30.0).warnings());
    }

    private static String nestedParentheses(int depth) {
        return "const b = " + "(".repeat(depth) + "1" + ")".repeat(depth) + ";";
    }

    private static String nestedTemplates(int depth) {
        return "const a = " + "`${".repeat(depth) + "1" + "}`".repeat(depth) + ";";
    }

    private static String notParsedWarning(Path dir, String position, String reason) {
        return notParsedWarning(dir, "src/deep.js", position, reason);
    }

    @Test
    void five_hundred_nested_levels_parse_and_the_next_one_is_not_parsed(@TempDir Path dir) throws Exception {
        assertEquals(List.of(), scoreAlone(dir.resolve("a"), nestedParentheses(500)).warnings());
        assertEquals(List.of(notParsedWarning(dir.resolve("b"), "1:511", "nested more than 500 levels deep")),
                scoreAlone(dir.resolve("b"), nestedParentheses(501)).warnings());
    }

    @Test
    void the_nesting_guard_counts_template_expressions(@TempDir Path dir) throws Exception {
        final String inARow = "const t = " + "`${a}`".repeat(600) + ";\n";

        assertEquals(List.of(notParsedWarning(dir.resolve("a"), "2:511", "nested more than 500 levels deep")),
                scoreAlone(dir.resolve("a"), inARow + nestedParentheses(501)).warnings());
        assertEquals(List.of(notParsedWarning(dir.resolve("b"), "1:1512", "nested more than 500 levels deep")),
                scoreAlone(dir.resolve("b"), nestedTemplates(501)).warnings());
    }

    @Test
    @Timeout(10)
    void a_file_that_passes_the_guard_and_overflows_the_parser_is_one_not_parsed_row(@TempDir Path dir)
            throws Exception {
        final ScoringResult result = scoreAlone(dir, "x = " + "!".repeat(100_000) + "a;");

        assertEquals(List.of(notParsedWarning(dir, "1:1", "nested too deeply")), result.warnings());
        assertEquals(dir.resolve("src/deep.js") + " (not parsed)",
                ScoreRows.row(result, dir.resolve("src/deep.js") + " (not parsed)").id().displayName());
    }

    @Test
    void a_source_the_fast_pass_rejects_is_parsed_by_the_full_pass(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("#f", 1), complexities(dir, js(
                "var a = new A.B(1)",
                "b.c(2, 3)",
                "function f() { return 1; }")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("complexityRules")
    void the_complexity_of_a_function_body(String label, String[] body, int expected, @TempDir Path dir)
            throws Exception {
        final String[] lines = Stream.concat(Stream.of("function run(a, b, c, xs, k, f) {"),
                Stream.concat(Stream.of(body), Stream.of("}"))).toArray(String[]::new);

        assertEquals(Map.of("#run", expected), complexities(dir, js(lines)));
    }

    private static Arguments rule(String label, int expected, String... body) {
        return Arguments.of(label, body, expected);
    }

    static Stream<Arguments> complexityRules() {
        return Stream.of(
                rule("a straight line", 1, "return 1;"),
                rule("if", 2, "if (a) { return 1; }", "return 2;"),
                rule("if and else", 2, "if (a) { return 1; } else { return 2; }"),
                rule("if and else if", 3, "if (a) { return 1; } else if (b) { return 2; }", "return 3;"),
                rule("while", 2, "while (a) { a--; }"),
                rule("do while", 2, "do { a--; } while (a);"),
                rule("for with a condition", 2, "for (let i = 0; i < 3; i++) { b = i; }"),
                rule("for in", 2, "for (const x in a) { b = x; }"),
                rule("for of", 2, "for (const x of a) { b = x; }"),
                rule("for without a condition adds nothing", 1, "for (;;) { break; }"),
                rule("for await", 2, "for await (const x of xs) { b = x; }"),
                rule("&&", 2, "return a && b;"),
                rule("||", 2, "return a || b;"),
                rule("?:", 2, "return a ? 1 : 2;"),
                rule("??", 2, "return a ?? b;"),
                rule("&&=", 2, "a &&= b;", "return a;"),
                rule("||=", 2, "a ||= b;", "return a;"),
                rule("??=", 2, "a ??= b;", "return a;"),
                rule("?.", 2, "return a?.b;"),
                rule("two ?. in a chain", 3, "return a?.b?.c;"),
                rule("?.()", 2, "return f?.();"),
                rule("?.[]", 2, "return a?.[k];"),
                rule("bitwise operators add nothing", 1, "return a & b | c;"),
                rule("switch with three cases and a default", 4,
                        "switch (a) { case 1: return 1; case 2: return 2; case 3: return 3; default: return 4; }"),
                rule("case labels sharing a body count once", 3,
                        "switch (a) { case 1: case 2: return 1; case 3: return 3; }"),
                rule("a trailing case label without a body counts once", 3,
                        "switch (a) { case 1: return 1; case 2: }"),
                rule("a switch with only a default adds nothing", 1, "switch (a) { default: return 1; }"),
                rule("try and catch add nothing", 1, "try { return 1; } catch (e) { return 2; }"),
                rule("try and finally add nothing", 1, "try { return 1; } finally { b = 2; }"),
                rule("a label adds nothing", 2, "outer: for (const x of xs) { break outer; }"),
                rule("operators inside strings, regular expressions, comments and template text add nothing", 1,
                        "const s = 'a && b || c?.d if (x)';",
                        "const r = /a&&b||c?.d/;",
                        "// if (a) && ||",
                        "/* a ? b : c */",
                        "return `a && b || c?.d if (x)`;"),
                rule("a template expression adds its own decisions", 2, "return `x${a ? b : c}y`;"));
    }

    @Test
    void a_function_istanbul_counts_as_never_called_scores_zero_although_v8_marks_its_line_as_run(@TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.fixtureIn(dir);

        final MethodScore clamp = ScoreRows.row(project.scoreReports(5.0, project.report()),
                dir + "/src/format.js#clamp");

        assertEquals(0.0, clamp.coverage());
        assertEquals(2.0, clamp.crap());
    }

    @Test
    void a_default_parameter_value_adds_nothing(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("#f", 1), complexities(dir, js("function f(a = b ? 1 : 2) { return a; }")));
    }

    @Test
    void an_if_inside_an_arrow_callback_counts_for_the_arrow_only(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("#run", 1, "#run$arrow@2", 2), complexities(dir, js(
                "function run(a) {",
                "    return () => { if (a) { return 1; } return 2; };",
                "}")));
    }

    @Test
    void an_arrow_inside_a_template_expression_is_a_row_of_its_own(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("#run", 1, "#run$arrow@2", 2), complexities(dir, js(
                "function run(a) {",
                "    return `x${(() => a ? 1 : 2)()}y`;",
                "}")));
    }

    private static final Map<String, Integer> PARSED = Map.of("#f", 1);

    private static final Map<String, Integer> NOT_PARSED = Map.of(" (not parsed)", 0);

    @ParameterizedTest(name = "{0}")
    @MethodSource("regexOrDivision")
    void a_slash_is_a_division_or_a_regular_expression_by_the_token_before_it(String label, String statement,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, js("function f(a, b, c, x, s, y) { " + statement + " }")));
    }

    static Stream<Arguments> regexOrDivision() {
        return Stream.of(
                Arguments.of("two divisions", "return a / b / c;", PARSED),
                Arguments.of("a division after a postfix increment", "x++ / 2;", PARSED),
                Arguments.of("a regular expression after return", "return /re/.test(s);", PARSED),
                Arguments.of("a regular expression after the closing parenthesis of an if is not read",
                        "if (x) /re/.test(y);", NOT_PARSED),
                Arguments.of("a regular expression after a closing brace on the next line", "if (x) {}\n/re/.test(y);",
                        Map.of("#f", 2)),
                Arguments.of("a slash inside a character class", "return /[/]/.test(s);", PARSED),
                Arguments.of("an escaped slash", "return /\\//.test(s);", PARSED),
                Arguments.of("a division after a member named of", "return o.of / 2 / 3;", PARSED),
                Arguments.of("a division after a member named from", "return o.from / 2 / 3;", PARSED),
                Arguments.of("a division after a member named like a keyword", "return o.in / 2 / 3;", PARSED),
                Arguments.of("a regular expression in an optional call", "return a?.(/x/);", Map.of("#f", 2)),
                Arguments.of("a tag in an optional call", "return a?.(<b/>);", Map.of("#f", 2)),
                Arguments.of("a regular expression in an optional index", "return a?.[/x/];", Map.of("#f", 2)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("strictness")
    void an_octal_literal_is_read_unless_a_directive_made_the_code_strict(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, source));
    }

    static Stream<Arguments> strictness() {
        return Stream.of(
                Arguments.of("no directive", js("var x = 0777;", "function f() {}"), PARSED),
                Arguments.of("a directive at the start of the file", js("'use strict';", "var x = 0777;",
                        "function f() {}"), NOT_PARSED),
                Arguments.of("a directive at the start of a function", js(
                        "function f() { 'use strict'; return 0777; }"), NOT_PARSED),
                Arguments.of("a double-quoted directive", js(
                        "function f() { \"use strict\"; return 0777; }"), NOT_PARSED),
                Arguments.of("a function inside the function of a directive", js(
                        "function f() { 'use strict'; function g() { return 0777; } }"), NOT_PARSED),
                Arguments.of("a string that is no directive", js(
                        "function f() { a(); 'use strict'; return 0777; }"), PARSED),
                Arguments.of("a directive of an earlier function stays after its closing brace", js(
                        "function f() { function g() { 'use strict'; } return 0777; }"), NOT_PARSED),
                Arguments.of("a directive in a block", js(
                        "function f() { if (a) { 'use strict'; } return 0777; }"), NOT_PARSED),
                Arguments.of("a directive stays after the function with a function in it closed", js(
                        "function a() { 'use strict'; function b() {} }", "var x = 0777;"), NOT_PARSED));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("bracesAndStartOfFile")
    void braces_in_templates_and_a_hashbang_are_told_by_where_they_stand(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, source));
    }

    static Stream<Arguments> bracesAndStartOfFile() {
        return Stream.of(
                Arguments.of("an object literal in a template expression", js(
                        "const s = `a${f({ a: 1 })}b`;", "function f() {}"), PARSED),
                Arguments.of("a template in a template expression", js(
                        "const s = `a${`b${x}c`}d`;", "function f() { return { a: 1 }; }"), PARSED),
                Arguments.of("a hashbang after the first token", js("a();", "#!/usr/bin/env node",
                        "function f() {}"), NOT_PARSED),
                Arguments.of("a regular expression as the first token", js("/ab+c/.test(x);", "function f() {}"),
                        PARSED));
    }

    @Test
    void a_stray_closing_brace_is_a_syntax_error(@TempDir Path dir) throws Exception {
        assertEquals(List.of(notParsedWarning(dir, "1:1", "no viable alternative at input '}'")),
                scoreAlone(dir, js("}", "function f() {}")).warnings());
    }

    @Test
    void a_hashbang_after_the_first_token_is_a_hash_and_no_hashbang(@TempDir Path dir) throws Exception {
        final String warning = scoreAlone(dir, js("a();", "#!/usr/bin/env node", "function f() {}")).warnings().get(0);

        assertTrue(warning.contains("(mismatched input '#' expecting"), warning);
    }

    private static String beside(String... lines) {
        return js(lines) + "function f() {}\n";
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("lineBreaks")
    void a_line_break_before_a_postfix_operator_ends_the_statement(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, source));
    }

    static Stream<Arguments> lineBreaks() {
        return Stream.of(
                Arguments.of("a line terminator", beside("let a = 1, b = 2;", "a", "++b;"), PARSED),
                Arguments.of("a comment with a line terminator", beside("let a = 1, b = 2;", "a /* c", " */++b;"),
                        PARSED),
                Arguments.of("a comment with a line terminator and a space", beside("let a = 1, b = 2;",
                        "a /* c", " */ ++b;"), PARSED),
                Arguments.of("a single-line comment", beside("let a = 1, b = 2;", "a // c", "++b;"), PARSED),
                Arguments.of("a comment without a line terminator", beside("let a = 1, b = 2;", "a /* c */ ++b;"),
                        NOT_PARSED));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("legacy")
    void legacy_syntax_in_a_cjs_file_parses_or_is_one_not_parsed_row(String label, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, "src/a.cjs", source));
    }

    static Stream<Arguments> legacy() {
        return Stream.of(
                Arguments.of("a with statement", js("function f() { with (o) { f(); } }"), PARSED),
                Arguments.of("an octal literal", js("function f() { return 010; }"), PARSED),
                Arguments.of("an html-style comment is not read", js(
                        "function f() { return 1; }",
                        "<!-- comment",
                        "function g() { return 2; }"), NOT_PARSED));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("extensions")
    void mjs_and_cjs_files_are_read_like_js_files(String label, String file, String source,
            Map<String, Integer> expected, @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, file, source));
    }

    static Stream<Arguments> extensions() {
        return Stream.of(
                Arguments.of("an ES module", "src/a.mjs", js(
                        "import { a } from './a.mjs';",
                        "export function f() { return a; }"),
                        Map.of("#f", 1)),
                Arguments.of("a CommonJS module", "src/a.cjs", js(
                        "const a = require('./a.cjs');",
                        "module.exports = function () { return a; };"),
                        Map.of("#$function@2", 1)));
    }
}
