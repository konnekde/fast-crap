package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.io.*;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.Supplier;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;
import static tech.konnek.fastcrap.modules.scoring.JavaScriptProjects.*;

/** How long the JavaScript parse may take for big, deep or odd files, and that it stops when interrupted. */
class JavaScriptParseBoundsTest {

    private static String zodShaped(int i) {
        return js(
                "export class ZodThing" + i + " extends ZodType {",
                "  kind = \"thing\";",
                "  code = \"invalid_string\";",
                "  note = \"checks run in order\";",
                "  _parse(input) {",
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
                "  email(message) { return this._addCheck({ kind: \"email\", message }); }",
                "  min(length, message) { return this._addCheck({ kind: \"min\" }); }",
                "  max(length, message) { return this._addCheck({ kind: \"max\" }); }",
                "  uuid(message) { return this._addCheck({ kind: \"uuid\", message }); }",
                "  trim() { return new ZodThing" + i + "({ ...this._def, checks: [{ kind: \"trim\" }] }); }",
                "  get isEmail() { return !!this._def.checks.find((ch) => ch.kind === \"email\"); }",
                "  get isUUID() { return !!this._def.checks.find((ch) => ch.kind === \"uuid\"); }",
                "  static create = (params) => { return new ZodThing" + i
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
        complexities(dir.resolve("warm"), zodShaped(0));
        final String source = IntStream.range(0, LARGE_FILE_BLOCKS).mapToObj(JavaScriptParseBoundsTest::zodShaped)
                .collect(Collectors.joining());

        final Map<String, Integer> rows = assertTimeout(Duration.ofMillis(LARGE_FILE_BOUND_MS),
                () -> complexities(dir, source));

        assertEquals(LARGE_FILE_BLOCKS * FUNCTIONS_PER_ZOD_SHAPED_BLOCK, rows.size());
    }

    private static final int FIRST_COMPOUND_EXPRESSION = 5;

    private static String variedExpression(Random random, int depth) {
        final int n = random.nextInt(100);
        final int choice = random.nextInt(depth < 3 ? 16 : 5);
        return choice < FIRST_COMPOUND_EXPRESSION ? leafExpression(choice, n)
                : compoundExpression(choice, n, () -> variedExpression(random, depth + 1));
    }

    private static String leafExpression(int choice, int n) {
        return switch (choice) {
            case 0 -> "a" + n;
            case 1 -> String.valueOf(n);
            case 2 -> "'s" + n + "'";
            case 3 -> "`t${a" + n + "}x`";
            case 4 -> "a" + n + ".b" + n;
            default -> throw new IllegalArgumentException("no leaf expression " + choice);
        };
    }

    private static String compoundExpression(int choice, int n, Supplier<String> inner) {
        return switch (choice) {
            case 5 -> "a" + n + "(" + inner.get() + ")";
            case 6 -> "(x" + n + ") => " + inner.get();
            case 7 -> "(x" + n + ") => { return " + inner.get() + "; }";
            case 8 -> "{ k" + n + ": " + inner.get() + ", ...a" + n + " }";
            case 9 -> "[" + inner.get() + ", " + inner.get() + "]";
            case 10 -> inner.get() + " ? " + inner.get() + " : " + inner.get();
            case 11 -> "new C" + n + "(" + inner.get() + ")";
            case 12 -> "a" + n + "?.b(" + inner.get() + ")";
            case 13 -> inner.get() + " || " + inner.get();
            case 14 -> "await a" + n;
            case 15 -> "a" + n + "[" + inner.get() + "]";
            default -> throw new IllegalArgumentException("no compound expression " + choice);
        };
    }

    private static String variedStatement(Random random, int depth) {
        final int n = random.nextInt(100);
        final String indent = "  ".repeat(depth + 2);
        final Supplier<String> block = () -> IntStream.range(0, 1 + random.nextInt(3))
                .mapToObj(i -> indent + "  " + variedStatement(random, depth + 1) + "\n").collect(Collectors.joining());
        return switch (random.nextInt(depth < 4 ? 11 : 6)) {
            case 0 -> "const v" + n + " = " + variedExpression(random, 0) + ";";
            case 1 -> "a" + n + "(" + variedExpression(random, 0) + ");";
            case 2 -> "a" + n + ".b" + n + " = " + variedExpression(random, 0) + ";";
            case 3 -> "return " + variedExpression(random, 0) + ";";
            case 4 -> "const { a" + n + ", b" + n + " } = " + variedExpression(random, 0) + ";";
            case 5 -> "throw new Error(" + variedExpression(random, 0) + ");";
            case 6 -> "if (" + variedExpression(random, 0) + ") {\n" + block.get() + indent + "}";
            case 7 -> "for (const x" + n + " of " + variedExpression(random, 0) + ") {\n" + block.get() + indent + "}";
            case 8 -> "while (" + variedExpression(random, 0) + ") {\n" + block.get() + indent + "}";
            case 9 -> "try {\n" + block.get() + indent + "} catch (e) {\n" + block.get() + indent + "}";
            default -> "switch (" + variedExpression(random, 0) + ") {\n" + indent + "  case " + n + ": {\n"
                    + block.get() + indent + "  }\n" + indent + "}";
        };
    }

    private static final int VARIED_METHODS = 60;

    @Test
    void a_class_of_varied_methods_parses_within_its_bound(@TempDir Path dir) throws Exception {
        complexities(dir.resolve("warm"), "src/a.js", IstanbulProject.THIN_SOURCE);
        final Random random = new Random(7);
        final String source = IntStream.range(0, VARIED_METHODS)
                .mapToObj(i -> "  m" + i + "(a, b) {\n"
                        + IntStream.range(0, 8).mapToObj(line -> "    " + variedStatement(random, 1) + "\n")
                                .collect(Collectors.joining())
                        + "  }\n")
                .collect(Collectors.joining("", "class Big extends Base {\n", "}\n"));

        final Map<String, Integer> rows = assertTimeout(Duration.ofMillis(SLOW_SHAPE_BOUND_MS),
                () -> complexities(dir, "src/b.js", source));

        assertEquals(VARIED_METHODS, rows.keySet().stream().filter(name -> name.matches("#Big\\.m\\d+")).count());
    }

    private static final int REJECTED_FILE_BOUND_MS = 300;

    @Test
    void a_large_file_the_fast_pass_rejects_parses_within_its_bound(@TempDir Path dir) throws Exception {
        final String rejected = "new (a())(b);\n";
        complexities(dir.resolve("warm"), zodShaped(0) + rejected);
        final String source = IntStream.range(0, LARGE_FILE_BLOCKS).mapToObj(JavaScriptParseBoundsTest::zodShaped)
                .collect(Collectors.joining()) + rejected;

        final Map<String, Integer> rows = assertTimeout(Duration.ofMillis(REJECTED_FILE_BOUND_MS),
                () -> complexities(dir, source));

        assertEquals(LARGE_FILE_BLOCKS * FUNCTIONS_PER_ZOD_SHAPED_BLOCK, rows.size());
    }

    private static String callbacksNested(String target, int depth) {
        return target + " = function () {\n"
                + IntStream.range(0, depth).mapToObj(i -> "subscribe(this, { next: (v" + i + ") => {\n")
                        .collect(Collectors.joining())
                + "x();\n" + "} });\n".repeat(depth) + "};\n";
    }

    private static final int SLOW_SHAPE_BOUND_MS = 2000;

    @ParameterizedTest(name = "{0}")
    @MethodSource("slowShapes")
    void a_slow_shape_parses_within_its_bound(String label, String source, int expectedRows, @TempDir Path dir)
            throws Exception {
        complexities(dir.resolve("warm"), "src/a.js", IstanbulProject.THIN_SOURCE);

        final Map<String, Integer> rows = assertTimeout(Duration.ofMillis(SLOW_SHAPE_BOUND_MS),
                () -> complexities(dir, "src/b.js", source));

        assertEquals(expectedRows, rows.size());
        assertEquals(List.of(), rows.keySet().stream().filter(name -> name.contains("not parsed")).toList());
    }

    static Stream<Arguments> slowShapes() {
        return Stream.of(
                Arguments.of("a function assigned to a property, with callbacks nested six deep",
                        callbacksNested("Observable.prototype.buffer", 6), 7),
                Arguments.of("a function assigned to an index, with callbacks nested five deep",
                        callbacksNested("Observable.prototype[buffer]", 5), 6));
    }

    @Test
    void the_parser_prints_nothing_itself(@TempDir Path dir) throws Exception {
        try (CapturedOutput printed = new CapturedOutput()) {
            scoreBrokenBesideAGoodFile(dir, 30.0);

            assertEquals("", printed.text());
        }
    }

    @Test
    @Timeout(30)
    void an_interrupt_while_a_file_parses_is_refused_and_leaves_the_thread_interrupted(@TempDir Path dir)
            throws Exception {
        final String manyFunctions = IntStream.range(0, 20_000)
                .mapToObj(i -> "function f%d() { return %d; }%n".formatted(i, i)).collect(Collectors.joining());
        final AtomicReference<IllegalStateException> refused = new AtomicReference<>();
        final AtomicBoolean interrupted = new AtomicBoolean();
        final Thread scorer = scoringThread(dir, manyFunctions, refused, interrupted);
        scorer.start();
        while (scorer.isAlive() && !isWaitingForAParse(scorer)) {
            Thread.onSpinWait();
        }
        scorer.interrupt();
        scorer.join();

        assertNotNull(refused.get());
        assertTrue(refused.get().getMessage().startsWith("interrupted while parsing "));
        assertTrue(interrupted.get());
    }

    private static Thread scoringThread(Path dir, String source, AtomicReference<IllegalStateException> refused,
            AtomicBoolean interrupted) {
        return new Thread(() -> {
            try {
                scoreAlone(dir, source);
            } catch (IllegalStateException e) {
                refused.set(e);
                interrupted.set(Thread.currentThread().isInterrupted());
            } catch (IOException | InvalidInput e) {
                throw new AssertionError(e);
            }
        });
    }

    private static boolean isWaitingForAParse(Thread thread) {
        return thread.getState().name().endsWith("WAITING") && Arrays.stream(thread.getStackTrace())
                .anyMatch(frame -> "java.util.concurrent.FutureTask".equals(frame.getClassName()));
    }
}
