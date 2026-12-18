package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;
import static tech.konnek.fastcrap.modules.scoring.IstanbulReports.*;

class IstanbulReportErrorsTest {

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
        final byte[] report = "{\"/r/a\u00ff.js\":{\"path\":\"/r/a\u00ff.js\",\"statementMap\":{},\"s\":{}}}"
                .getBytes(StandardCharsets.ISO_8859_1);

        assertCannotRead(dir, refused(dir, report).getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("truncatedReports")
    void a_truncated_report_is_a_read_error(String label, String report, @TempDir Path dir) throws Exception {
        final InvalidInput refusal = refused(dir, report);

        assertCannotRead(dir, refusal.getMessage());
        assertNotNull(refusal.getCause());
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

    private static String entriesOfEmptyFunctions(IstanbulProject project, Path dir, int files, String padding)
            throws IOException {
        final StringBuilder entries = new StringBuilder("{");
        for (int i = 0; i < files; i++) {
            final Path file = dir.resolve("src/f" + i + ".js");
            project.file("src/f" + i + ".js", "function f" + i + "() {}\n");
            entries.append(i == 0 ? "" : ",").append(quote(file.toString())).append(":{\"path\":")
                    .append(quote(file.toString())).append(",\"statementMap\":{},\"s\":{},\"fnMap\":{\"0\":{\"decl\":")
                    .append("{\"start\":").append(position(1, 9)).append("}}},\"f\":{\"0\":1},")
                    .append("\"inputSourceMap\":{\"sourcesContent\":[\"").append(padding).append("\"]}}");
        }
        return entries.append("}").toString();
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
            out.write(entriesOfEmptyFunctions(project, dir, files, padding));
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
}
