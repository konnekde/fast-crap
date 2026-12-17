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
import static tech.konnek.fastcrap.modules.scoring.TypeScriptProjects.*;

/** What a TypeScript file does to the run when it is broken, nested too deep or large, and how long it takes. */
class TypeScriptParseBoundsTest {

    @Test
    void a_file_with_a_syntax_error_is_one_row_and_the_other_files_are_scored(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/broken.ts", "function ( \n");

        final MethodScore broken = ScoreRows.row(result, dir.resolve("src/broken.ts") + " (not parsed)");
        assertEquals(0, broken.complexity());
        assertEquals(0.0, broken.coverage());
        assertEquals(300.0, broken.crap());
        assertEquals(10.0, broken.crapLoad());
        assertEquals(dir.resolve("src/broken.ts").toString(), broken.id().file());
        assertEquals(List.of(notParsedWarning(dir, "src/broken.ts", "1:1",
                "no viable alternative at input 'function'")), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.ts") + "#one").coverage());
    }

    private static String nested(String open, String close, int depth, String inner) {
        return open.repeat(depth) + inner + close.repeat(depth);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("tooDeep")
    void five_hundred_nested_levels_parse_and_the_next_one_is_not_parsed(String label, String prefix, String open,
            String close, String inner, String position, @TempDir Path dir) throws Exception {
        assertEquals(List.of(), scoreBeside(dir.resolve("a"), "src/deep.ts",
                prefix + nested(open, close, 500, inner) + ";").warnings());
        assertEquals(List.of(notParsedWarning(dir.resolve("b"), "src/deep.ts", position,
                "nested more than 500 levels deep")),
                scoreBeside(dir.resolve("b"), "src/deep.ts", prefix + nested(open, close, 501, inner) + ";")
                        .warnings());
    }

    static Stream<Arguments> tooDeep() {
        return Stream.of(
                Arguments.of("parentheses", "const b = ", "(", ")", "1", "1:511"),
                Arguments.of("brackets", "const b = ", "[", "]", "1", "1:511"),
                Arguments.of("braces", "", "{", "}", "", "1:501"),
                Arguments.of("template expressions", "const b = ", "`${", "}`", "1", "1:1512"));
    }

    @Test
    @Timeout(10)
    void ten_thousand_nested_parentheses_are_one_not_parsed_row_and_no_error_escapes(@TempDir Path dir)
            throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/deep.ts",
                "const b = " + nested("(", ")", 10_000, "1") + ";");

        assertEquals(List.of(notParsedWarning(dir, "src/deep.ts", "1:511", "nested more than 500 levels deep")),
                result.warnings());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.ts") + "#one").coverage());
    }

    @Test
    @Timeout(10)
    void a_file_that_passes_the_guard_and_overflows_the_parser_is_one_not_parsed_row(@TempDir Path dir)
            throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/deep.ts", "x = " + "!".repeat(100_000) + "a;");

        assertEquals(List.of(notParsedWarning(dir, "src/deep.ts", "1:1", "nested too deeply")), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.ts") + "#one").coverage());
    }

    @Test
    @Timeout(10)
    void type_arguments_pass_the_guard(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, "src/deep.ts",
                "let v: " + "Array<".repeat(10_000) + "number" + ">".repeat(10_000) + ";\nfunction f() {}\n");

        assertEquals(List.of(notParsedWarning(dir, "src/deep.ts", "1:1", "nested too deeply")), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, dir.resolve("src/one.ts") + "#one").coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("quietReads")
    void reading_a_source_prints_nothing(String label, String source, @TempDir Path dir) throws Exception {
        try (CapturedOutput printed = new CapturedOutput()) {
            final Map<String, Integer> rows = complexities(dir, "src/a.ts", source);

            assertEquals("", printed.text());
            assertEquals(Map.of("#f", 1), rows);
        }
    }

    static Stream<Arguments> quietReads() {
        return Stream.of(
                Arguments.of("a character no lexer rule names is dropped and the file parses",
                        ts("function f() { return 1; } \u00a7")),
                Arguments.of("a less-than sign that opens no type arguments",
                        ts("function f(a, b) { return a < b; }")));
    }

    private static String block(int i) {
        return ts(
                "export interface Shape" + i + "<T = unknown, K extends keyof T = keyof T> "
                        + "{ id: number; get(key: K): T[K]; }",
                "type Mapped" + i + "<T> = { readonly [P in keyof T]?: T[P] extends Function ? never : T[P] };",
                "type Cond" + i + "<T> = T extends string ? 'a' : T extends number ? 'b' : never;",
                "export class Cart" + i + "<T = Item> extends Base<T> implements Shape" + i + "<T> {",
                "    private readonly items: Array<Map<string, T>> = [];",
                "    constructor(public id: number, private tax: number = 0) { super(); }",
                "    add(x: number): void;",
                "    add(x: string): void;",
                "    add(x: number | string): void { if (typeof x === 'number' && x > 0) { this.tax += x; } }",
                "    total(): number {",
                "        return this.items.length > 0 "
                        + "? this.items.map((i): number => i.size).reduce((a, b) => a + b, 0) : 0;",
                "    }",
                "    first(): T | undefined { return this.items[0]?.get('k') as T | undefined; }",
                "    compare(a: number, b: number, c: number, d: number): boolean {",
                "        if (a < b && c > d) { return true; }",
                "        return g(a < b, c > (d));",
                "    }",
                "    pick<K extends keyof T>(k: K): T[K] {",
                "        const r = f<number>(1) ?? 0;",
                "        return (this as any)[k] satisfies T[K];",
                "    }",
                "    pending(a: boolean, b: number, c: number, d: number) { return a ? (b) : c => d; }",
                "}");
    }

    private static final int ROWS_PER_BLOCK = 10;

    @Test
    @Timeout(5)
    void a_file_of_five_thousand_lines_scores_in_under_five_seconds(@TempDir Path dir) throws Exception {
        final int blocks = 5000 / block(0).split("\n").length + 1;
        final String source = IntStream.range(0, blocks).mapToObj(TypeScriptParseBoundsTest::block)
                .collect(Collectors.joining());

        final Map<String, Integer> rows = complexities(dir, "src/a.ts", source);

        assertEquals(blocks * ROWS_PER_BLOCK, rows.size());
        assertEquals(List.of(), rows.keySet().stream().filter(name -> name.contains("not parsed")).toList());
    }

    private static String zodShaped(int i) {
        return ts(
                "export class ZodThing" + i + "<T extends string = string> extends ZodType<T, ZodThingDef, T> {",
                "  readonly kind: string = \"thing\";",
                "  readonly code: string = \"invalid_string\";",
                "  readonly note: string = \"checks run in order\";",
                "  _parse(input: ParseInput): ParseReturnType<T> {",
                "    if (this._def.coerce) {",
                "      input.data = String(input.data);",
                "    }",
                "    for (const check of this._def.checks) {",
                "      if (check.kind === \"min\") {",
                "        if (input.data.length < check.value) {",
                "          addIssueToContext(ctx, { code: ZodIssueCode.too_small, minimum: check.value });",
                "        }",
                "      } else if (check.kind === \"email\") {",
                "        if (!emailRegex" + i + ".test(input.data)) {",
                "          addIssueToContext(ctx, { validation: \"email\", code: ZodIssueCode.invalid_string });",
                "        }",
                "      } else if (check.kind === \"regex\") {",
                "        if (!check.regex.test(input.data)) {",
                "          addIssueToContext(ctx, { validation: \"regex\", code: ZodIssueCode.invalid_string });",
                "        }",
                "      }",
                "    }",
                "    return { status: status.value, value: input.data };",
                "  }",
                "  email(message?: errorUtil.ErrMessage) { return this._addCheck({ kind: \"email\", message }); }",
                "  min(length: number, message?: errorUtil.ErrMessage) { return this._addCheck({ kind: \"min\" }); }",
                "  max(length: number, message?: errorUtil.ErrMessage) { return this._addCheck({ kind: \"max\" }); }",
                "  uuid(message?: errorUtil.ErrMessage) { return this._addCheck({ kind: \"uuid\", message }); }",
                "  trim() { return new ZodThing" + i + "({ ...this._def, checks: [{ kind: \"trim\" }] }); }",
                "  get isEmail() { return !!this._def.checks.find((ch) => ch.kind === \"email\"); }",
                "  get isUUID() { return !!this._def.checks.find((ch) => ch.kind === \"uuid\"); }",
                "  static create = (params?: RawCreateParams): ZodThing" + i + " => { return new ZodThing" + i
                        + "({ checks: [], typeName: \"ZodThing\", ...processCreateParams(params) }); };",
                "}",
                "const emailRegex" + i + " = /^[a-z0-9.!#$%&'*+/=?^_`{|}~-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)*$/i;",
                "const uuidRegex" + i + " = /^[0-9a-fA-F]{8}\\b-[0-9a-fA-F]{4}\\b-[0-9a-fA-F]{12}$/i;",
                "const cuidRegex" + i + " = /^c[^\\s-]{8,}$/i;",
                "const ulidRegex" + i + " = /^[0-9A-HJKMNP-TV-Z]{26}$/;",
                "const datetimeRegex" + i + " = /^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$/;",
                "const nanoidRegex" + i + " = /^[a-z0-9_-]{21}$/i;",
                "const jwtRegex" + i + " = /^[A-Za-z0-9-_]+\\.[A-Za-z0-9-_]+\\.[A-Za-z0-9-_]*$/;",
                "const durationRegex" + i + " = /^[-+]?P(?!$)(?:(?:[-+]?\\d+Y)|(?:[-+]?\\d+[.,]\\d+Y$))?$/;",
                "const emojiRegex" + i + " = /^(\\p{Extended_Pictographic}|\\p{Emoji_Component})+$/u;");
    }

    private static final int LARGE_FILE_BOUND_MS = 700;

    private static final int LARGE_FILE_BLOCKS = 67;

    private static final int FUNCTIONS_PER_ZOD_SHAPED_BLOCK = 11;

    @Test
    void a_large_file_lexes_in_linear_time(@TempDir Path dir) throws Exception {
        complexities(dir.resolve("warm"), "src/a.ts", zodShaped(0));
        final String source = IntStream.range(0, LARGE_FILE_BLOCKS).mapToObj(TypeScriptParseBoundsTest::zodShaped)
                .collect(Collectors.joining());

        final Map<String, Integer> rows = assertTimeout(Duration.ofMillis(LARGE_FILE_BOUND_MS),
                () -> complexities(dir, "src/b.ts", source));

        assertEquals(LARGE_FILE_BLOCKS * FUNCTIONS_PER_ZOD_SHAPED_BLOCK, rows.size());
    }

    private static String callbacksNested(int depth) {
        return "Observable.prototype[buffer] = function () {\n"
                + IntStream.range(0, depth).mapToObj(i -> "subscribe(this, { next: (v" + i + ") => {\n")
                        .collect(Collectors.joining())
                + "x();\n" + "} });\n".repeat(depth) + "};\n";
    }

    private static final int SLOW_SHAPE_BOUND_MS = 2000;

    @ParameterizedTest(name = "{0}")
    @MethodSource("slowShapes")
    void a_slow_shape_parses_in_under_two_seconds(String label, String source, int expectedRows, @TempDir Path dir)
            throws Exception {
        complexities(dir.resolve("warm"), "src/a.ts", ONE);

        final Map<String, Integer> rows = assertTimeout(Duration.ofMillis(SLOW_SHAPE_BOUND_MS),
                () -> complexities(dir, "src/b.ts", source));

        assertEquals(expectedRows, rows.size());
        assertEquals(List.of(), rows.keySet().stream().filter(name -> name.contains("not parsed")).toList());
    }

    static Stream<Arguments> slowShapes() {
        return Stream.of(
                Arguments.of("a function assigned to an index, with callbacks nested four deep", callbacksNested(4), 5),
                Arguments.of("a chain of two thousand comparisons",
                        "const x = " + "a < ".repeat(2000) + "b;\nfunction f() {}\n", 1));
    }

    @Test
    @Timeout(5)
    void one_expression_spanning_three_thousand_lines_scores_in_under_five_seconds(@TempDir Path dir)
            throws Exception {
        final int callbacks = 200;
        final String filler = IntStream.range(0, 13)
                .mapToObj(i -> "const v" + i + ": number = a.n < b ? 1 : 2;\n").collect(Collectors.joining());
        final String source = "createRule({\n    meta: { type: 'problem' },\n    create(context) {\n"
                + "        return {\n            'X'(node: T): void {\n"
                + ("register<A<B>>((a: A<B>, b?: C): D => {\n" + filler).repeat(callbacks)
                + "});\n".repeat(callbacks) + "            },\n        };\n    },\n});\n";

        final Map<String, Integer> rows = complexities(dir, "src/a.ts", source);

        assertEquals(callbacks + 2, rows.size());
        assertEquals(List.of(), rows.keySet().stream().filter(name -> name.contains("not parsed")).toList());
    }

    @Test
    @Timeout(5)
    void generated_code_with_ten_thousand_members_parses(@TempDir Path dir) throws Exception {
        final String union = IntStream.range(0, 10_000).mapToObj(i -> "'a" + i + "'")
                .collect(Collectors.joining(" | ", "type Icon = ", ";\n"));
        final String members = IntStream.range(0, 10_000).mapToObj(i -> "A" + i + " = " + i)
                .collect(Collectors.joining(",\n    ", "enum Big {\n    ", ",\n}\n"));

        assertEquals(Map.of("#f", 1), complexities(dir, "src/a.ts", union + members + "function f() {}\n"));
    }
}
