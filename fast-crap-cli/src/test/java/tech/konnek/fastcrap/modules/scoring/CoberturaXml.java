package tech.konnek.fastcrap.modules.scoring;

import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

/** Builders for a hand-written Cobertura report in the layout of PHPUnit and istanbul-reports. */
public final class CoberturaXml {

    private static final String HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><coverage>";

    private static final String TAIL = "<packages><package name=\"p\"><classes>%s</classes></package></packages>"
            + "</coverage>";

    private CoberturaXml() {
    }

    public static String hit(int line, long hits) {
        return "<line number=\"%d\" hits=\"%d\"/>".formatted(line, hits);
    }

    public static String branchLine(int line, long hits, String conditionCoverage) {
        return "<line number=\"%d\" hits=\"%d\" branch=\"true\" condition-coverage=\"%s\"/>".formatted(line, hits,
                conditionCoverage);
    }

    public static String coberturaMethod(String name, String... lines) {
        return "<method name=\"%s\"><lines>%s</lines></method>".formatted(name, String.join("", lines));
    }

    public static String coberturaClass(String filename, String methods, String... lines) {
        return "<class filename=\"%s\"><methods>%s</methods><lines>%s</lines></class>".formatted(filename, methods,
                String.join("", lines));
    }

    public static String sources(String... directories) {
        return Arrays.stream(directories).map("<source>%s</source>"::formatted)
                .collect(Collectors.joining("", "<sources>", "</sources>"));
    }

    public static String lineCoverageWarning(Path report) {
        return "fast-crap: %s is a Cobertura report, which has no statements; its files are scored by line coverage"
                .formatted(report);
    }

    static String document(String sources, List<String> classes) {
        return HEAD + sources + TAIL.formatted(String.join("", classes));
    }
}
