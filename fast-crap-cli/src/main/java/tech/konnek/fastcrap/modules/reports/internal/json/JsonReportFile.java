package tech.konnek.fastcrap.modules.reports.internal.json;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.internal.ReportFile;
import tech.konnek.fastcrap.modules.scoring.MethodScore;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class JsonReportFile implements ReportFile {

    private static final int INDENT = 2;

    private static final String QUOTE = "\"";

    private static final String NEWLINE = "\n";

    private static final String SEPARATOR = ",\n";

    private static final String METHODS = "methods";

    private static final String CRAP_LOAD = "crap_load";

    private final String version;

    public JsonReportFile(String version) {
        this.version = version;
    }

    @Override
    public void save(ScoringResult result, ReportFiles files, Path file) throws IOException {
        Files.writeString(file, document(result) + NEWLINE);
    }

    private String document(ScoringResult result) {
        final Summary summary = result.summary();
        return object(
                member("tool", quoted("fast-crap")),
                member("version", quoted(version)),
                member("coverage_kind", quoted(summary.coverage().name().toLowerCase(Locale.ROOT))),
                member("threshold", number(summary.threshold())),
                member("summary", object(
                        member(METHODS, String.valueOf(summary.methods())),
                        member("methods_above_threshold", String.valueOf(summary.aboveThreshold())),
                        member("percent_above_threshold", number(summary.percentAboveThreshold())),
                        member("highest_crap", number(summary.highest())),
                        member(CRAP_LOAD, number(summary.crapLoad())))),
                member(METHODS, array(result.scores().stream().map(JsonReportFile::method).toList())));
    }

    private static String method(MethodScore score) {
        return object(
                member("class", quoted(score.id().className())),
                member("method", quoted(score.id().methodName())),
                member("descriptor", quoted(score.id().descriptor())),
                member("display_name", quoted(score.id().displayName())),
                member("complexity", String.valueOf(score.complexity())),
                member("coverage", number(score.coverage())),
                member("crap", number(score.crap())),
                member(CRAP_LOAD, number(score.crapLoad())),
                member("above_threshold", String.valueOf(score.aboveThreshold())));
    }

    private static String object(String... members) {
        return enclosed("{", List.of(members), "}");
    }

    private static String array(List<String> items) {
        return enclosed("[", items, "]");
    }

    private static String enclosed(String open, List<String> items, String close) {
        return String.join("", open, NEWLINE, String.join(SEPARATOR, items).indent(INDENT), close);
    }

    private static String member(String name, String value) {
        return "%s: %s".formatted(quoted(name), value);
    }

    private static String quoted(String text) {
        return text.chars().mapToObj(character -> escaped((char) character))
                .collect(Collectors.joining("", QUOTE, QUOTE));
    }

    private static String escaped(char character) {
        return switch (character) {
            case '"' -> "\\\"";
            case '\\' -> "\\\\";
            default -> character < ' ' ? "\\u%04x".formatted((int) character) : String.valueOf(character);
        };
    }

    private static String number(double value) {
        return Double.toString(value);
    }
}
