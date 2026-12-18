package tech.konnek.fastcrap.modules.scoring;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** What the Istanbul report tests share: building a report entry, scoring it, and naming a refusal. */
final class IstanbulReports {

    private static final ObjectMapper JSON = new ObjectMapper();

    private IstanbulReports() {
    }

    static String quote(Object value) throws IOException {
        return JSON.writeValueAsString(value);
    }

    static String position(int line, int column) {
        return "{\"line\":" + line + ",\"column\":" + column + "}";
    }

    static String thinEntry(String file, String statementEnd, String extra) throws IOException {
        return quote(file) + ":{\"path\":" + quote(file)
                + ",\"statementMap\":{\"0\":{\"start\":" + position(1, 17) + ",\"end\":" + statementEnd + "}},"
                + "\"s\":{\"0\":1},\"fnMap\":{\"0\":{\"name\":\"one\",\"decl\":{\"start\":" + position(1, 9)
                + ",\"end\":" + position(1, 12) + "},\"loc\":{\"start\":" + position(1, 0) + ",\"end\":"
                + position(1, 28) + "},\"line\":1}},\"f\":{\"0\":1}" + extra + "}";
    }

    static ScoringResult scored(Path dir, String report) throws Exception {
        return scored(dir, report.getBytes(StandardCharsets.UTF_8));
    }

    static ScoringResult scored(Path dir, byte[] report) throws Exception {
        return scored(dir, report, CoverageKind.INSTRUCTION);
    }

    static ScoringResult scored(Path dir, String report, CoverageKind kind) throws Exception {
        return scored(dir, report.getBytes(StandardCharsets.UTF_8), kind);
    }

    static ScoringResult scored(Path dir, byte[] report, CoverageKind kind) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .coverage(kind);
        project.writeReport(report);
        return project.scoreReports(30.0, project.report());
    }

    static InvalidInput refused(Path dir, String report) throws Exception {
        return refused(dir, report.getBytes(StandardCharsets.UTF_8));
    }

    static InvalidInput refused(Path dir, byte[] report) throws Exception {
        final Locale before = Locale.getDefault();
        Locale.setDefault(Locale.ROOT);
        try {
            return assertThrows(InvalidInput.class, () -> scored(dir, report));
        } finally {
            Locale.setDefault(before);
        }
    }

    static String reportOf(Path dir) {
        return dir.resolve("coverage/coverage-final.json").toString();
    }

    static String cannotRead(Path dir, String cause) {
        return "fast-crap: cannot read " + reportOf(dir) + " (" + cause + ")";
    }

    static void assertCannotRead(Path dir, String message) {
        assertTrue(message.startsWith("fast-crap: cannot read " + reportOf(dir) + " ("), message);
        assertTrue(message.endsWith(")"), message);
    }

    static final String ONE_STATEMENT = "{\"0\":{\"start\":" + position(1, 17) + "}}";

    static final String ONE_FUNCTION = "{\"0\":{\"decl\":{\"start\":" + position(1, 9) + "}}}";

    static String entry(Path dir, String statementMap, String s, String fnMap, String f) throws IOException {
        return quote(dir.resolve("src/one.js").toString()) + ":{\"path\":" + quote(dir.resolve("src/one.js").toString())
                + ",\"statementMap\":" + statementMap + ",\"s\":" + s + ",\"fnMap\":" + fnMap + ",\"f\":" + f + "}";
    }

    static String entry(Path dir, String branchMap, String b) throws IOException {
        final String one = entry(dir, ONE_STATEMENT, "{\"0\":1}", ONE_FUNCTION, "{\"0\":1}");
        return one.substring(0, one.length() - 1) + ",\"branchMap\":" + branchMap + ",\"b\":" + b + "}";
    }

    static String branchLoc(int line, int column) {
        return "{\"loc\":{\"start\":" + position(line, column) + ",\"end\":" + position(line, column + 1) + "}}";
    }
}
