package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static tech.konnek.fastcrap.modules.scoring.IstanbulProject.*;
import static tech.konnek.fastcrap.modules.scoring.SourceScoringSupport.*;
import static tech.konnek.fastcrap.modules.scoring.TypeScriptProjects.notParsedWarning;

class VueScoringTest {

    private static final String ROOT_SCRIPT = """
            <script>
            function one() { return 1; }
            </script>
            """;

    private static ScoringResult score(Path dir, String source, Hit... hits) throws Exception {
        return IstanbulProject.at(dir).file("src/App.vue", source).istanbul(hits).score(30.0);
    }

    private static String vue(Path dir, String function) {
        return dir.resolve("src/App.vue") + function;
    }

    private static void assertOnly(Path dir, String source, String... functions) throws Exception {
        final ScoringResult result = score(dir, source);

        assertEquals(Stream.of(functions).map(function -> vue(dir, function)).toList(), names(result));
        assertEquals(List.of(), result.warnings());
    }

    private static ScoringResult scoreBeside(Path dir, String source) throws Exception {
        return IstanbulProject.at(dir).file("src/one.js", THIN_SOURCE).istanbul(THIN_COVERAGE)
                .file("src/App.vue", source).istanbul().score(30.0);
    }

    private static String oneJs(Path dir) {
        return dir.resolve("src/one.js") + "#one";
    }

    @Test
    void a_script_block_is_read(@TempDir Path dir) throws Exception {
        final ScoringResult result = score(dir, """
                <template><div/></template>
                <script>
                function one() { return 1; }
                </script>
                """, stmt(3, 17, 1), call(3, 9, 1));

        assertEquals(List.of(vue(dir, "#one")), names(result));
        assertEquals(List.of(), result.warnings());
        assertEquals(1, ScoreRows.row(result, vue(dir, "#one")).complexity());
        assertEquals(1.0, ScoreRows.row(result, vue(dir, "#one")).coverage());
    }

    @Test
    void a_function_keeps_its_vue_line(@TempDir Path dir) throws Exception {
        final ScoringResult result = score(dir, """
                <template>
                  <div>
                    <p v-if="a">x</p>
                  </div>
                </template>

                <script>
                function one(a) { if (a) { return 1; } return 2; }
                </script>
                """, call(8, 9, 1), stmt(8, 27, 1), stmt(2, 0, 0));

        assertEquals(List.of(vue(dir, "#one")), names(result));
        assertEquals(List.of(), result.warnings());
        assertEquals(2, ScoreRows.row(result, vue(dir, "#one")).complexity());
        assertEquals(1.0, ScoreRows.row(result, vue(dir, "#one")).coverage());
    }

    @Test
    void a_column_on_the_script_tags_line_is_the_vue_column(@TempDir Path dir) throws Exception {
        final ScoringResult result = score(dir, """
                <template>
                  <div/>
                </template>
                <script>const abcd = 1 2;
                </script>
                """);

        assertEquals(List.of(vue(dir, " (not parsed)")), names(result));
        assertEquals(List.of(notParsedWarning(dir, "src/App.vue", "4:24", "no viable alternative at input '2'")),
                result.warnings());
    }

    @Test
    void a_count_inside_the_script_tags_text_is_held_by_no_function(@TempDir Path dir) throws Exception {
        final ScoringResult result = score(dir, """
                <template>
                  <div/>
                </template>
                <script>function one() { return 1; }</script>
                """, call(4, 17, 1), stmt(4, 25, 1), stmt(4, 3, 0));

        assertEquals(List.of(vue(dir, "#one")), names(result));
        assertEquals(1.0, ScoreRows.row(result, vue(dir, "#one")).coverage());
    }

    @Test
    void a_script_setup_block_is_read(@TempDir Path dir) throws Exception {
        assertOnly(dir, """
                <script setup>
                function inc() { return 1; }
                </script>
                """, "#inc");
    }

    @Test
    void both_blocks_are_read(@TempDir Path dir) throws Exception {
        final ScoringResult result = score(dir, """
                <script>
                function a() { return 1; }
                </script>
                <script setup>
                function b() { return 2; }
                </script>
                """, call(2, 9, 1), stmt(2, 17, 1), call(5, 9, 1), stmt(5, 17, 1));

        assertEquals(List.of(vue(dir, "#a"), vue(dir, "#b")), names(result));
        assertEquals(List.of(), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, vue(dir, "#a")).coverage());
        assertEquals(1.0, ScoreRows.row(result, vue(dir, "#b")).coverage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void one_language_across_blocks(String label, String first, String second, String params,
            @TempDir Path dir) throws Exception {
        final ScoringResult result = score(dir, """
                %s
                function a(%s) { return n; }
                </script>
                %s
                function b(%s) { return n; }
                </script>
                """.formatted(first, params, second, params), call(2, 9, 1), stmt(2, 17, 1), call(5, 9, 1),
                stmt(5, 17, 1));

        assertEquals(List.of(vue(dir, "#a"), vue(dir, "#b")), names(result));
        assertEquals(List.of(), result.warnings());
    }

    static Stream<Arguments> one_language_across_blocks() {
        return Stream.of(
                Arguments.of("no lang and lang=\"js\" read untyped", "<script>", "<script lang=\"js\">", "n"),
                Arguments.of("lang=\"ts\" and lang='ts' read typed", "<script lang=\"ts\">",
                        "<script setup lang='ts'>", "n: number"));
    }

    @Test
    void lang_ts_reads_typescript_without_jsx(@TempDir Path dir) throws Exception {
        assertOnly(dir, """
                <script setup lang="ts">
                function one(n: number): number { return n; }
                const id = <T>(x: T) => x;
                </script>
                """, "#id", "#one");
    }

    @Test
    void no_lang_is_javascript(@TempDir Path dir) throws Exception {
        final ScoringResult result = score(dir, """
                <script setup>
                function one(n: number): number { return n; }
                const id = <T>(x: T) => x;
                </script>
                """);

        assertEquals(List.of(vue(dir, " (not parsed)")), names(result));
        assertEquals(List.of(notParsedWarning(dir, "src/App.vue", "3:23", "token recognition error at: '>'")),
                result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"lang=\"ts\"", "lang='ts'", "lang=ts", "lang=ts setup"})
    void lang_is_read_quoted_and_unquoted(String attributes, @TempDir Path dir) throws Exception {
        assertOnly(dir, """
                <script %s>
                function one(n: number): number { return n; }
                </script>
                """.formatted(attributes), "#one");
    }

    @Test
    void lang_jsx_is_javascript(@TempDir Path dir) throws Exception {
        assertOnly(dir, """
                <script lang="jsx">
                const A = () => <div/>;
                </script>
                """, "#A");
    }

    @Test
    void lang_tsx_reads_jsx(@TempDir Path dir) throws Exception {
        assertOnly(dir, """
                <script lang="tsx">
                const A = (): JSX.Element => <div/>;
                </script>
                """, "#A");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void start_tag_forms(String label, String tag, int line, @TempDir Path dir) throws Exception {
        final ScoringResult result = score(dir, tag + """

                function one(x: T): T { return x; }
                </script>
                """, call(line, 9, 1), stmt(line, 24, 1));

        assertEquals(List.of(vue(dir, "#one")), names(result));
        assertEquals(List.of(), result.warnings());
        assertEquals(1.0, ScoreRows.row(result, vue(dir, "#one")).coverage());
    }

    static Stream<Arguments> start_tag_forms() {
        return Stream.of(
                Arguments.of("a double-quoted generic holding >", "<script setup lang=\"ts\" "
                        + "generic=\"T extends Record<string, unknown>\">", 2),
                Arguments.of("a single-quoted generic holding >", "<script setup lang=\"ts\" "
                        + "generic='T extends Record<string, unknown>'>", 2),
                Arguments.of("a tag split over lines", """
                        <script setup
                          lang="ts"
                          generic="T extends Record<string, unknown>"
                        >""", 5));
    }

    @Test
    void a_script_body_may_hold_less_than_and_close_like_text(@TempDir Path dir) throws Exception {
        final ScoringResult result = score(dir, """
                <script>
                function one(a, b) { return a < b ? '<b>' + a + '</b>' : '</scripts>'; }
                </script >
                """);

        assertEquals(List.of(vue(dir, "#one")), names(result));
        assertEquals(List.of(), result.warnings());
        assertEquals(2, ScoreRows.row(result, vue(dir, "#one")).complexity());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"<template>", "<template lang=\"html\">"})
    void a_script_inside_the_template_is_template_text(String open, @TempDir Path dir) throws Exception {
        assertOnly(dir, open + "<div><script>function t() {}</script></div></template>\n" + ROOT_SCRIPT, "#one");
    }

    @Test
    void a_commented_close_tag_does_not_end_the_template(@TempDir Path dir) throws Exception {
        assertOnly(dir, "<template><div><!-- </template> --><script>function t() {}</script></div></template>\n"
                + ROOT_SCRIPT, "#one");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"<template>", "<template lang=\"html\">"})
    void a_nested_template_is_counted(String open, @TempDir Path dir) throws Exception {
        assertOnly(dir, open + "<div><template #x><b/></template><script>function t() {}</script></div></template>\n"
                + ROOT_SCRIPT, "#one");
    }

    @Test
    void a_self_closing_nested_template_does_not_count(@TempDir Path dir) throws Exception {
        assertOnly(dir, "<template><div><template #x/></div></template>\n" + ROOT_SCRIPT, "#one");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void custom_blocks_are_raw_text(String label, String block, @TempDir Path dir) throws Exception {
        assertOnly(dir, block + "\n" + ROOT_SCRIPT, "#one");
    }

    static Stream<Arguments> custom_blocks_are_raw_text() {
        return Stream.of(
                Arguments.of("a block named like a script", "<script-docs>function t() {}</script-docs>"),
                Arguments.of("a tag name is case-sensitive", "<SCRIPT>function t() {}</SCRIPT>"),
                Arguments.of("an i18n block holding a script", """
                        <i18n>{"x": "<script>function t() {}</script>"}</i18n>"""),
                Arguments.of("a pug template is raw text", """
                        <template lang="pug">
                        p <!-- x
                        </template>"""),
                Arguments.of("a pug template holding a template tag is raw text", """
                        <template lang="pug">
                        p <template>
                        </template>"""));
    }

    @Test
    void a_style_block_is_never_parsed(@TempDir Path dir) throws Exception {
        assertOnly(dir, ROOT_SCRIPT + """
                <style scoped>
                .a { color: red; }
                <script>function t() {}</script>
                </style>
                """, "#one");
    }

    @Test
    void a_root_comment_is_skipped(@TempDir Path dir) throws Exception {
        assertOnly(dir, "<!-- <script lang=\"ts\">function t(): void {}</script> -->\n" + ROOT_SCRIPT, "#one");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"<i18n src=\"./en.json\"/>", "<style src=\"./a.css\"\n/>", "<template/>"})
    void a_self_closing_block_has_no_body(String block, @TempDir Path dir) throws Exception {
        assertOnly(dir, block + "\n" + ROOT_SCRIPT, "#one");
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"<template><div/></template>\n", "<template><div/></template>\n<script setup></script>\n"})
    void a_file_without_script_code_scores_nothing_and_says_nothing(String source, @TempDir Path dir)
            throws Exception {
        final IstanbulProject alone = IstanbulProject.at(dir.resolve("alone")).file("src/App.vue", source).istanbul();
        final Path report = alone.writeReport();

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> alone.scoreReports(30.0, report));

        assertEquals("fast-crap: no functions to score in " + report, refusal.getMessage());
        assertEquals(List.of(), refusal.warnings());
        final ScoringResult beside = scoreBeside(dir.resolve("beside"), source);
        assertEquals(List.of(oneJs(dir.resolve("beside"))), names(beside));
        assertEquals(List.of(), beside.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"<script src=\"./a.js\"/>", "<script src=\"./a.js\"></script>",
            "<script src=\"./a.js\">function t() {}</script>"})
    void a_src_script_contributes_nothing(String block, @TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, block + "\n");

        assertEquals(List.of(oneJs(dir)), names(result));
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void a_src_script_names_no_language(@TempDir Path dir) throws Exception {
        final ScoringResult coffee = scoreBeside(dir.resolve("coffee"),
                "<script lang=\"coffee\" src=\"./a.coffee\"></script>\n");
        final ScoringResult typed = scoreBeside(dir.resolve("typed"), """
                <script lang="ts" src="./a.ts"></script>
                <script setup>function b() {}</script>
                """);

        assertEquals(List.of(oneJs(dir.resolve("coffee"))), names(coffee));
        assertEquals(List.of(), coffee.warnings());
        assertEquals(List.of(vue(dir.resolve("typed"), "#b"), oneJs(dir.resolve("typed"))), names(typed));
        assertEquals(List.of(), typed.warnings());
    }

    @Test
    void an_unknown_lang_is_skipped_with_a_warning(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, """
                <script lang="coffee">
                function t() {}
                </script>
                """);

        assertEquals(List.of(oneJs(dir)), names(result));
        assertEquals(List.of("fast-crap: skipped " + vue(dir, "")
                + " -- script lang \"coffee\" is not JavaScript or TypeScript"), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void mixed_langs_are_skipped_with_a_warning(String label, String first, String second, @TempDir Path dir)
            throws Exception {
        final ScoringResult result = scoreBeside(dir, first + "function a() {}</script>\n" + second
                + "function b(): void {}</script>\n");

        assertEquals(List.of(oneJs(dir)), names(result));
        assertEquals(List.of("fast-crap: skipped " + vue(dir, "")
                + " -- its script blocks use different languages"), result.warnings());
    }

    static Stream<Arguments> mixed_langs_are_skipped_with_a_warning() {
        return Stream.of(
                Arguments.of("javascript beside typescript", "<script>", "<script setup lang=\"ts\">"),
                Arguments.of("an unknown language beside typescript is mixed, not unknown",
                        "<script lang=\"coffee\">", "<script setup lang=\"ts\">"));
    }

    @Test
    void a_generated_script_is_left_out(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, """
                <script>
                /** @generated */
                function one() {}
                </script>
                """);

        assertEquals(List.of(oneJs(dir)), names(result));
        assertEquals(List.of(), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void a_truncated_file_never_stops_the_run(String label, String source, List<String> functions,
            @TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, source);

        assertEquals(Stream.concat(functions.stream().map(function -> vue(dir, function)),
                Stream.of(oneJs(dir))).toList(), names(result));
        assertEquals(List.of(), result.warnings());
    }

    static Stream<Arguments> a_truncated_file_never_stops_the_run() {
        return Stream.of(
                Arguments.of("an unclosed script runs to the end", """
                        <script>
                        function t() { return 1;
                        }
                        """, List.of("#t")),
                Arguments.of("an unclosed template", "<template><div>\n<script>function t() {}", List.of()),
                Arguments.of("an unclosed comment", "<!-- \n<script>function t() {}</script>", List.of()),
                Arguments.of("an unclosed start tag", "<script lang=\"ts", List.of()));
    }

    @Test
    void a_missing_vue_entry_stops_the_run(@TempDir Path dir) throws Exception {
        final String gone = dir.toAbsolutePath() + "/src/Gone.vue";
        final IstanbulProject project = IstanbulProject.at(dir).istanbulNamed(gone, stmt(1, 0, 1));
        final Path report = project.writeReport();

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: " + report + " names " + gone + ", which does not exist; give --sources <dir> "
                + "when the tests ran elsewhere", refusal.getMessage());
    }

    @Test
    void exclude_lets_a_missing_vue_entry_pass(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/one.js", THIN_SOURCE)
                .istanbul(THIN_COVERAGE).istanbulNamed(dir.toAbsolutePath() + "/src/Gone.vue", stmt(1, 0, 1));

        final ScoringResult result = project.scoreReportsFiltered(excluding("**/*.vue"), 30.0,
                project.writeReport());

        assertEquals(List.of(oneJs(dir)), names(result));
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void a_vue_entry_is_found_under_sources(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/App.vue", ROOT_SCRIPT)
                .istanbulNamed(NAMED + "/src/App.vue", call(2, 9, 1), stmt(2, 17, 1));

        final ScoringResult result = project.scoreReportsFrom(List.of(dir), 30.0, project.writeReport());

        assertEquals(List.of(vue(dir, "#one")), names(result));
        assertEquals(List.of(), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void a_very_long_start_tag_never_stops_the_run(String label, String tag, @TempDir Path dir) throws Exception {
        assertOnly(dir, tag + "\nfunction one() { return 1; }\n</script>\n", "#one");
    }

    static Stream<Arguments> a_very_long_start_tag_never_stops_the_run() {
        return Stream.of(
                Arguments.of("fifty thousand unquoted attributes", "<script " + "a ".repeat(50_000) + ">"),
                Arguments.of("a generic of a hundred thousand characters",
                        "<script setup lang=\"ts\" generic=\"" + "x".repeat(100_000) + "\">"));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"lang = \"ts\"", "lang= 'ts'"})
    void spaces_around_equals_in_lang(String attributes, @TempDir Path dir) throws Exception {
        assertOnly(dir, """
                <script %s>
                function one(n: number): number { return n; }
                </script>
                """.formatted(attributes), "#one");
    }

    @Test
    void spaces_around_equals_in_src(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBeside(dir, "<script src = \"./a.js\">function t() {}</script>\n");

        assertEquals(List.of(oneJs(dir)), names(result));
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void an_empty_src_is_no_src(@TempDir Path dir) throws Exception {
        assertOnly(dir, "<script src=\"\">\nfunction one() { return 1; }\n</script>\n", "#one");
    }
}
