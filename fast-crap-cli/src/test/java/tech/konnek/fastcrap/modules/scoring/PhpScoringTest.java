package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.method;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.stmt;

class PhpScoringTest {

    private static String php(String... lines) {
        return "<?php\n" + String.join("\n", lines) + "\n";
    }

    private static Map<String, Integer> complexities(Path dir, String source) throws Exception {
        return PhpProject.at(dir).file("src/A.php", source).clover().score(30.0).scores().stream()
                .collect(Collectors.toMap(score -> score.id().displayName(), MethodScore::complexity));
    }

    private static Map<String, Double> coverages(Path dir, String source, String... clover) throws Exception {
        return PhpProject.at(dir).file("src/A.php", source).clover(clover).score(30.0).scores().stream()
                .collect(Collectors.toMap(score -> score.id().displayName(), MethodScore::coverage));
    }

    @Test
    void a_closure_and_its_method_each_take_the_counts_of_their_own_lines(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("App\\A::run", 0.5, "App\\A::run$closure@5", 1.0), coverages(dir, php(
                "namespace App;",
                "class A { function run() {",
                "    $a = 1;",
                "    $f = function () {",
                "        return 2;",
                "    };",
                "    return $f;",
                "} }"),
                method(3, "run", 1), stmt(4, 1), stmt(5, 1), stmt(6, 1), stmt(8, 0)));
    }

    @Test
    void two_closures_on_one_line_are_told_apart_by_column_and_both_get_the_lines_count(@TempDir Path dir)
            throws Exception {
        assertEquals(Map.of("App\\A::run", 1.0, "App\\A::run$closure@4:13", 1.0, "App\\A::run$closure@4:40", 1.0),
                coverages(dir, php(
                        "namespace App;",
                        "class A { function run() {",
                        "    return [function () { return 1; }, function () { return 2; }];",
                        "} }"),
                        method(3, "run", 1), stmt(4, 3)));
    }

    @Test
    void a_count_outside_every_function_is_dropped(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("App\\A::run", 0.0), coverages(dir, php(
                "namespace App;",
                "class A { function run() {",
                "    return 1;",
                "} }",
                "$later = 2;"),
                method(3, "run", 0), stmt(1, 9), stmt(2, 9), stmt(4, 0), stmt(6, 9), stmt(7, 9)));
    }

    @Test
    void a_method_count_goes_to_the_function_starting_on_its_line(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("App\\A::first", 0.0, "App\\A::second", 1.0), coverages(dir, php(
                "namespace App;",
                "class A {",
                "    function first() {}",
                "    function second() {}",
                "}"),
                method(4, "first", 0), method(5, "second", 2)));
    }

    @Test
    void a_method_never_called_scores_zero_whatever_its_statements_say(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("App\\A::run", 0.0), coverages(dir, php(
                "namespace App;",
                "class A { function run() {",
                "    return 1;",
                "} }"),
                method(3, "run", 0), stmt(4, 1)));
    }

    @Test
    void one_method_is_parsed(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("App\\A::run", 1), complexities(dir, PhpProject.THIN_SOURCE));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("names")
    void functions_are_named_after_their_place(String label, String source, Map<String, Integer> expected,
            @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, source));
    }

    static Stream<Arguments> names() {
        return Stream.of(
                Arguments.of("a method and a namespaced function", php(
                        "namespace App\\Service;",
                        "class Parser { function parse() { return 1; } }",
                        "namespace App\\Util;",
                        "function format_price() { return 1; }"),
                        Map.of("App\\Service\\Parser::parse", 1, "App\\Util\\format_price", 1)),
                Arguments.of("a function in the global namespace has no leading backslash", php(
                        "function format_price() { return 1; }"),
                        Map.of("format_price", 1)),
                Arguments.of("a constructor is a row of its own", php(
                        "namespace App\\Service;",
                        "class Parser { function __construct() { $this->a = 1; } }"),
                        Map.of("App\\Service\\Parser::__construct", 1)),
                Arguments.of("a trait method", php(
                        "namespace App\\Concerns;",
                        "trait HasTotal { function total() { return 1; } }"),
                        Map.of("App\\Concerns\\HasTotal::total", 1)),
                Arguments.of("a method of an anonymous class", php(
                        "namespace App;",
                        "class Order {",
                        "    function build() {",
                        "        $a = 1;",
                        "        $b = 2;",
                        "        $c = 3;",
                        "        $d = 4;",
                        "        $e = 5;",
                        "        $f = 6;",
                        "        $g = 7;",
                        "        return new class { function handle() { return 1; } };",
                        "    }",
                        "}"),
                        Map.of("App\\Order::build", 1, "App\\Order::build$class@12::handle", 1)),
                Arguments.of("a closure is a row of its own and does not raise its parent", php(
                        "namespace App\\Service;",
                        "class Parser {",
                        "    function parse() {",
                        "        $x = 1;",
                        "        return function () use ($x) {",
                        "            return $x;",
                        "        };",
                        "    }",
                        "}"),
                        Map.of("App\\Service\\Parser::parse", 1, "App\\Service\\Parser::parse$closure@6", 1)),
                Arguments.of("a closure inside a function", php(
                        "namespace App\\Util;",
                        "function format_price() {",
                        "    return function () { return 1; };",
                        "}"),
                        Map.of("App\\Util\\format_price", 1, "App\\Util\\format_price$closure@4", 1)),
                Arguments.of("a closure inside a closure", php(
                        "namespace App;",
                        "class A { function run() {",
                        "    $x = 1;",
                        "    return function () {",
                        "        return function () { return 1; };",
                        "    };",
                        "} }"),
                        Map.of("App\\A::run", 1, "App\\A::run$closure@5", 1, "App\\A::run$closure@5$closure@6", 1)),
                Arguments.of("an arrow function is a row of its own", php(
                        "namespace App;",
                        "class A { function run($a, $b) {",
                        "    return fn () => $a ?? $b;",
                        "} }"),
                        Map.of("App\\A::run", 1, "App\\A::run$arrow@4", 2)),
                Arguments.of("a static arrow function is a row of its own", php(
                        "namespace App;",
                        "class A { function run() {",
                        "    return static fn ($x) => $x ?? 0;",
                        "} }"),
                        Map.of("App\\A::run", 1, "App\\A::run$arrow@4", 2)),
                Arguments.of("an arrow function with a return type is a row of its own", php(
                        "namespace App;",
                        "class A { function run() {",
                        "    return fn (int $x): int => $x > 0 ? $x : 0;",
                        "} }"),
                        Map.of("App\\A::run", 1, "App\\A::run$arrow@4", 2)),
                Arguments.of("new in a parameter default", php(
                        "function f(Logger $l = new NullLogger()) { return 1; }"),
                        Map.of("f", 1)),
                Arguments.of("new in a promoted constructor parameter default", php(
                        "namespace App;",
                        "class A { public function __construct(private Clock $c = new SystemClock()) {} }"),
                        Map.of("App\\A::__construct", 1)),
                Arguments.of("an abstract method gives no row", php(
                        "namespace App;",
                        "abstract class A {",
                        "    abstract function run();",
                        "    function ok() { return 1; }",
                        "}"),
                        Map.of("App\\A::ok", 1)),
                Arguments.of("an interface method gives no row", php(
                        "namespace App;",
                        "interface I { function run(); }",
                        "class A { function ok() { return 1; } }"),
                        Map.of("App\\A::ok", 1)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("complexityRules")
    void the_complexity_of_a_method_body(String label, String[] body, int expected, @TempDir Path dir)
            throws Exception {
        final String[] lines = Stream.concat(Stream.of("namespace App;", "class A { function run($a, $b) {"),
                Stream.concat(Stream.of(body), Stream.of("} }"))).toArray(String[]::new);

        assertEquals(Map.of("App\\A::run", expected), complexities(dir, php(lines)));
    }

    private static Arguments rule(String label, int expected, String... body) {
        return Arguments.of(label, body, expected);
    }

    static Stream<Arguments> complexityRules() {
        return Stream.of(
                rule("a straight line", 1, "return 1;"),
                rule("if", 2, "if ($a) { return 1; }", "return 2;"),
                rule("if and elseif", 3, "if ($a) { return 1; } elseif ($b) { return 2; }", "return 3;"),
                rule("if and else if", 3, "if ($a) { return 1; } else if ($b) { return 2; }", "return 3;"),
                rule("if, elseif and else in the alternative syntax", 3,
                        "if ($a):", "    return 1;", "elseif ($b):", "    return 2;", "else:", "    return 3;",
                        "endif;"),
                rule("switch in the alternative syntax", 3,
                        "switch ($a):", "    case 1: return 1;", "    case 2: return 2;", "endswitch;"),
                rule("foreach in the alternative syntax", 2, "foreach ($a as $x):", "    $b = $x;", "endforeach;"),
                rule("while", 2, "while ($a) { $a--; }"),
                rule("do while", 2, "do { $a--; } while ($a);"),
                rule("for with a condition", 2, "for ($i = 0; $i < 3; $i++) { $b = $i; }"),
                rule("foreach", 2, "foreach ($a as $x) { $b = $x; }"),
                rule("for without a condition adds nothing", 1, "for (;;) { break; }"),
                rule("&&", 2, "return $a && $b;"),
                rule("||", 2, "return $a || $b;"),
                rule("and", 2, "return $a and $b;"),
                rule("or", 2, "return $a or $b;"),
                rule("?:", 2, "return $a ? 1 : 2;"),
                rule("short ?:", 2, "return $a ?: 2;"),
                rule("??", 2, "return $a ?? $b;"),
                rule("??=", 2, "$a ??= $b;", "return $a;"),
                rule("?->", 2, "return $a?->b;"),
                rule("xor adds nothing", 1, "return $a xor $b;"),
                rule("switch with three cases and a default", 4,
                        "switch ($a) { case 1: return 1; case 2: return 2; case 3: return 3; default: return 4; }"),
                rule("case labels sharing a body count once", 3,
                        "switch ($a) { case 1: case 2: return 1; case 3: return 3; }"),
                rule("match with three arms", 4, "return match ($a) { 1 => 'a', 2 => 'b', 3 => 'c' };"),
                rule("match arms sharing a result count once", 3, "return match ($a) { 1, 2 => 'a', 3 => 'c' };"),
                rule("match with a default arm", 4,
                        "return match ($a) { 1 => 'a', 2 => 'b', 3 => 'c', default => 'd' };"),
                rule("try and catch add nothing", 1, "try { return 1; } catch (\\Exception $e) { return 2; }"),
                rule("try and finally add nothing", 1, "try { return 1; } finally { $a = 2; }"));
    }

    @Test
    void a_default_parameter_value_adds_nothing(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("f", 1), complexities(dir,
                php("function f($a = PHP_INT_SIZE > 4 ? 1 : 2) { return $a; }")));
    }

    @Test
    void an_if_inside_a_closure_counts_for_the_closure_only(@TempDir Path dir) throws Exception {
        assertEquals(Map.of("App\\A::run", 1, "App\\A::run$closure@4", 2), complexities(dir, php(
                "namespace App;",
                "class A { function run($a) {",
                "    return function () use ($a) { if ($a) { return 1; } return 2; };",
                "} }")));
    }

    private static final String BROKEN_AT_LINE_3_COLUMN_9 = php(
            "namespace App;",
            "$abcd = ;");

    private static final String BROKEN_BY_THE_LEXER_AT_LINE_3_COLUMN_8 = "<?php\nnamespace App;\n$a = \"x\\";

    private static ScoringResult scoreBrokenBesideAGoodFile(Path dir, double threshold) throws Exception {
        return scoreBesideAGoodFile(dir, BROKEN_AT_LINE_3_COLUMN_9, threshold);
    }

    private static ScoringResult scoreBesideAGoodFile(Path dir, String broken, double threshold) throws Exception {
        return PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE).clover(PhpProject.THIN_CLOVER.toArray(
                String[]::new)).file("src/Broken.php", broken).clover().score(threshold);
    }

    @Test
    void a_file_with_a_syntax_error_is_one_row_and_the_other_files_are_scored(@TempDir Path dir) throws Exception {
        final ScoringResult result = scoreBrokenBesideAGoodFile(dir, 30.0);

        final MethodScore broken = ScoreRows.row(result, dir.resolve("src/Broken.php") + " (not parsed)");
        assertEquals(0, broken.complexity());
        assertEquals(0.0, broken.coverage());
        assertEquals(300.0, broken.crap());
        assertEquals(10.0, broken.crapLoad());
        assertEquals(2, result.scores().size());
        assertEquals(1.0, ScoreRows.row(result, "App\\A::run").coverage());
    }

    @Test
    void the_warning_names_the_position_of_the_first_error(@TempDir Path dir) throws Exception {
        assertEquals(List.of("fast-crap: cannot parse " + dir.resolve("src/Broken.php") + ":3:9 ("
                + "no viable alternative at input '$abcd = ;'"
                + "); scored as 10 x the threshold -- exclude it with --exclude"),
                scoreBrokenBesideAGoodFile(dir, 30.0).warnings());
    }

    @Test
    void the_warning_names_the_position_of_a_character_the_lexer_rejects(@TempDir Path dir) throws Exception {
        assertEquals(List.of("fast-crap: cannot parse " + dir.resolve("src/Broken.php") + ":3:8 ("
                + "token recognition error at: '\\'"
                + "); scored as 10 x the threshold -- exclude it with --exclude"),
                scoreBesideAGoodFile(dir, BROKEN_BY_THE_LEXER_AT_LINE_3_COLUMN_8, 30.0).warnings());
    }

    @Test
    void a_heredoc_opener_followed_by_text_on_its_line_is_no_heredoc(@TempDir Path dir) throws Exception {
        final String broken = php("function a() { return 1; }", "$x = <<<EOT x", "foo", "EOT;");

        assertEquals(List.of("fast-crap: cannot parse " + dir.resolve("src/Broken.php") + ":3:6 ("
                + "no viable alternative at input '$x = <<'"
                + "); scored as 10 x the threshold -- exclude it with --exclude"),
                scoreBesideAGoodFile(dir, broken, 30.0).warnings());
    }

    @Test
    void a_closing_script_tag_ends_php_only_in_a_script_element_marked_as_php(@TempDir Path dir) throws Exception {
        final String warning = scoreBesideAGoodFile(dir, php("function a() { return 1; }", "</script>"), 30.0)
                .warnings().get(0);

        assertTrue(warning.contains("(extraneous input '<' expecting"), warning);
    }

    @Test
    void a_file_nested_too_deeply_is_one_not_parsed_row_and_no_error_escapes(@TempDir Path dir) throws Exception {
        final String nested = "(".repeat(10_000) + "1" + ")".repeat(10_000);

        final ScoringResult result = assertTimeoutPreemptively(Duration.ofSeconds(10), () ->
                PhpProject.at(dir).file("src/Deep.php", php("$a = " + nested + ";")).clover().score(30.0));

        assertEquals(List.of(dir.resolve("src/Deep.php") + " (not parsed)"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(1, result.warnings().size());
    }

    @Test
    void a_file_nested_past_the_guard_but_overflowing_the_parser_is_one_not_parsed_row(@TempDir Path dir)
            throws Exception {
        final ScoringResult result = assertTimeoutPreemptively(Duration.ofSeconds(10), () ->
                PhpProject.at(dir).file("src/Deep.php", php("$x = " + "!".repeat(100_000) + "a;")).clover()
                        .score(30.0));

        assertEquals(List.of(dir.resolve("src/Deep.php") + " (not parsed)"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of("fast-crap: cannot parse " + dir.resolve("src/Deep.php") + ":1:1 (nested too deeply); "
                + "scored as 10 x the threshold -- exclude it with --exclude"), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("brokenSources")
    void the_parser_prints_nothing_itself(String label, String broken, @TempDir Path dir) throws Exception {
        final PrintStream out = System.out;
        final PrintStream err = System.err;
        final ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            scoreBesideAGoodFile(dir, broken, 30.0);
        } finally {
            System.setOut(out);
            System.setErr(err);
        }

        assertEquals("", printed.toString(StandardCharsets.UTF_8));
    }

    static Stream<Arguments> brokenSources() {
        return Stream.of(
                Arguments.of("a syntax error", BROKEN_AT_LINE_3_COLUMN_9),
                Arguments.of("a character the lexer rejects", BROKEN_BY_THE_LEXER_AT_LINE_3_COLUMN_8));
    }

    @Test
    void a_source_the_fast_pass_rejects_is_parsed_by_the_full_pass(@TempDir Path dir) throws Exception {
        final Path file = dir.resolve("src/A.php");

        assertEquals(Map.of(file + "$arrow@3", 1, file + "$arrow@4", 1), complexities(dir, php(
                "$factor = 10;",
                "$a=fn($n)=>$n * $factor;",
                "$nums = array_map(fn($n) => $n * $factor, [1, 2, 3, 4]);")));
    }

    @Test
    void a_closure_at_file_level_is_named_after_the_file(@TempDir Path dir) throws Exception {
        final Path file = dir.resolve("src/A.php");

        assertEquals(Map.of(file + "$closure@2", 1), complexities(dir, php("$f = function () { return 1; };")));
    }

    private static String text(String... lines) {
        return String.join("\n", lines) + "\n";
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("textAroundCode")
    void the_text_around_the_code_is_lexed_apart_from_it(String label, String source, Map<String, Integer> expected,
            @TempDir Path dir) throws Exception {
        assertEquals(expected, complexities(dir, source));
    }

    static Stream<Arguments> textAroundCode() {
        return Stream.of(
                Arguments.of("a heredoc ended by its identifier and a semicolon", php(
                        "function a($c) { $x = <<<EOT",
                        "hello $c",
                        "EOT;",
                        "    return $x; }",
                        "function b() { return 1; }"),
                        Map.of("a", 1, "b", 1)),
                Arguments.of("a heredoc ended by its identifier alone", php(
                        "function a($c) { $x = <<<EOT",
                        "hello $c",
                        "EOT",
                        ";",
                        "    return $x; }",
                        "function b() { return 1; }"),
                        Map.of("a", 1, "b", 1)),
                Arguments.of("a heredoc whose identifier is followed by an argument", php(
                        "function a($c) { return f(<<<EOT",
                        "hello",
                        "EOT",
                        ", 1); }",
                        "function b() { return 1; }"),
                        Map.of("a", 1, "b", 1)),
                Arguments.of("a nowdoc", php(
                        "function a($c) { $x = <<<'EOT'",
                        "hello $c",
                        "EOT;",
                        "    return $x; }",
                        "function b() { return 1; }"),
                        Map.of("a", 1, "b", 1)),
                Arguments.of("a heredoc of several lines with lines that only look like its end", php(
                        "function a() { $x = <<<EOT",
                        "line one",
                        "EOTX;",
                        "foo;",
                        "EOT;",
                        "    return $x; }",
                        "function b() { return 1; }"),
                        Map.of("a", 1, "b", 1)),
                Arguments.of("a closing tag after an expression ends the statement", text(
                        "<?php $x = 1 ?>",
                        "html",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("a closing tag after a semicolon", text(
                        "<?php $x = 1; ?>",
                        "html",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("a closing tag after an opening brace", text(
                        "<?php function a($x) { if ($x) { ?>",
                        "html",
                        "<?php } return 1; }"),
                        Map.of("a", 2)),
                Arguments.of("a closing tag after a closing brace", text(
                        "<?php function a($x) { if ($x) { echo 1; } ?>",
                        "html",
                        "<?php return 1; }"),
                        Map.of("a", 2)),
                Arguments.of("a closing tag after a colon", text(
                        "<?php function a($x) { if ($x): ?>",
                        "html",
                        "<?php endif; return 1; }"),
                        Map.of("a", 2)),
                Arguments.of("a closing tag ends a line comment", text(
                        "<?php $x = 1 // note ?>",
                        "html",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("a closing tag ends a hash comment", text(
                        "<?php $x = 1 # note ?>",
                        "html",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("an echo tag", text(
                        "<p><?= $x ?></p>",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("ASP tags", text(
                        "<% function a() { return 1; } %>",
                        "<%= $x %>"),
                        Map.of("a", 1)),
                Arguments.of("PHP inside a script element marked as PHP", text(
                        "<script language=\"php\">",
                        "function a() { return 1; }",
                        "</script>",
                        "<script language=\"javascript\">var x = 1;</script>",
                        "<?php function b() { return 1; }"),
                        Map.of("a", 1, "b", 1)),
                Arguments.of("PHP inside the text of a script element", text(
                        "<script type=\"text/javascript\">",
                        "if (a < b) { var x = \"<?php echo 1; ?>\"; }",
                        "</script>",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("a style element", text(
                        "<style type=\"text/css\">",
                        ".a > .b { color: red; }",
                        "</style>",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("PHP inside the attributes of an element", text(
                        "<a href='<?php echo $x; ?>' title=\"t <?php echo $y; ?>\" class=5 id=#fff><br/><input></a>",
                        "<div <?php echo 1; ?>>x</div>",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("an XML declaration, a doctype and a comment", text(
                        "<?xml version=\"1.0\"?>",
                        "<!DOCTYPE html>",
                        "<!-- c -->",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("a variable in curly braces inside a string", php(
                        "function a($x) { return \"v: {$x[1]} and {$x->p} ok\"; }",
                        "function b() { return 1; }"),
                        Map.of("a", 1, "b", 1)),
                Arguments.of("a closing brace inside a string is text", php(
                        "function a($x) { $s = \"{ $x }\"; return $s . \"}\"; }"),
                        Map.of("a", 1)),
                Arguments.of("a shebang line at the start", text(
                        "#!/usr/bin/env php",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("a shebang line after other text", text(
                        "<p>x</p>",
                        "#!/bin/sh",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("a hash that is no shebang", text(
                        "<p>x</p>",
                        "# not a shebang",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("a shebang line swallows the rest of its line at the start of the file", text(
                        "#!/bin/sh <?php function a() { return 1; } ?>",
                        "<?php function b() { return 1; }"),
                        Map.of("b", 1)),
                Arguments.of("a shebang line swallows the rest of its line after a line break", text(
                        "",
                        "#!/bin/sh <?php function a() { return 1; } ?>",
                        "<?php function b() { return 1; }"),
                        Map.of("b", 1)),
                Arguments.of("a hash and a bang after code is text", text(
                        "<?php function b() { return 1; } ?>#!/bin/sh <?php function a() { return 1; }"),
                        Map.of("a", 1, "b", 1)),
                Arguments.of("a closing tag right after a semicolon leaves no statement of its own", text(
                        "<?php if ($a) b();?><?php else { c(); }",
                        "function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("PHP inside a style element is text", text(
                        "<style>",
                        "a { <?php function z() { return 1; } ?> }",
                        "</style>",
                        "<?php function a() { return 1; }"),
                        Map.of("a", 1)),
                Arguments.of("a brace and a space in a string is text and no interpolation", php(
                        "function a() { return \"{ x y }\"; }"),
                        Map.of("a", 1)));
    }
}
