package tech.konnek.fastcrap.modules.reports.internal;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.RunMode;
import tech.konnek.fastcrap.modules.scoring.MethodScore;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public final class ConsoleSummary {

    private static final double PERCENT = 100.0;

    private static final int DELETE = 0x7F;

    private static final String TABLE_ROW = "%7s  %3s  %8s  %s";

    private final String version;

    public ConsoleSummary(String version) {
        this.version = version;
    }

    List<String> lines(ScoringResult result, ReportFiles files, RunMode mode) {
        final Summary summary = result.summary();
        final List<String> lines = new ArrayList<>();
        lines.add(format("fast-crap %s -- coverage: %s, threshold: %.1f", version,
                summary.coverage().name().toLowerCase(Locale.ROOT), summary.threshold()));
        lines.add(format("Scored %d methods: %d above the threshold (%.1f%%), highest %.1f, CRAP load %.1f",
                summary.methods(), summary.aboveThreshold(), summary.percentAboveThreshold(),
                summary.highest(), summary.crapLoad()));
        if (summary.aboveThreshold() > 0) {
            lines.add("");
            lines.add(format(TABLE_ROW, "CRAP", "CC", "COVERAGE", "METHOD"));
            result.scores().stream().filter(MethodScore::aboveThreshold).map(ConsoleSummary::row)
                    .forEach(lines::add);
            lines.add("");
        }
        files.html().ifPresent(file -> lines.add(format("HTML report: %s", file)));
        lines.add(ending(summary, mode));
        return lines;
    }

    private static String ending(Summary summary, RunMode mode) {
        if (summary.aboveThreshold() == 0) {
            return format("OK: no method above the threshold %.1f", summary.threshold());
        }
        return switch (mode) {
            case GATE -> format("FAILED: %d methods above the threshold %.1f", summary.aboveThreshold(),
                    summary.threshold());
            case REPORT_ONLY -> format("REPORT ONLY: %d methods above the threshold %.1f; the build is not failed",
                    summary.aboveThreshold(), summary.threshold());
        };
    }

    private static String row(MethodScore score) {
        return format(TABLE_ROW, format("%.1f", score.crap()), score.complexity(),
                format("%.1f%%", score.coverage() * PERCENT), printable(score.id().displayName()));
    }

    private static String printable(String text) {
        return text.chars().mapToObj(ConsoleSummary::escaped).collect(Collectors.joining());
    }

    private static String escaped(int character) {
        if (character < ' ' || character == DELETE) {
            return "\\u%04x".formatted(character);
        }
        return Character.toString(character);
    }

    private static String format(String pattern, Object... arguments) {
        return String.format(Locale.ROOT, pattern, arguments);
    }
}
