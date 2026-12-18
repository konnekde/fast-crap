package tech.konnek.fastcrap.modules.scoring;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

/**
 * A small PHP project in a temporary directory: sources written as given, one hand-written Clover report in
 * PHPUnit's layout naming them by absolute path, scored through {@code ScoringFactory.sourceScoring()}.
 */
public final class PhpProject {

    public static final String THIN_SOURCE = """
            <?php
            namespace App;
            class A {
                function run() { return 1; }
            }
            """;

    public static final List<String> THIN_CLOVER = List.of(stmt(4, 1), method(4, "run", 1));

    private static final List<String> FIXTURE_SOURCES = List.of("src/Service/Parser.php", "src/helpers.php",
            "src/Broken.php");

    private static final String REPORT_HEAD = """
            <?xml version="1.0" encoding="UTF-8"?>
            <coverage generated="1700000000"><project timestamp="1700000000">""";

    private static final String REPORT_TAIL = "</project></coverage>";

    private final Path dir;

    private final List<String> files = new ArrayList<>();

    private final List<String> classes = new ArrayList<>();

    private CoverageKind kind = CoverageKind.INSTRUCTION;

    private Path baseDirectory = Path.of("").toAbsolutePath();

    private Path current;

    private PhpProject(Path dir) {
        this.dir = dir;
    }

    public static PhpProject at(Path dir) {
        return new PhpProject(dir);
    }

    public static PhpProject fixtureIn(Path dir) throws IOException {
        return fixtureIn(dir, dir.toAbsolutePath().toString());
    }

    public static PhpProject fixtureIn(Path dir, String root) throws IOException {
        final PhpProject project = fixtureSourcesIn(dir);
        project.writeReport(template("clover.xml.template", root));
        return project;
    }

    public static PhpProject coberturaFixtureIn(Path dir) throws IOException {
        return coberturaFixtureIn(dir, dir.toAbsolutePath().toString());
    }

    public static PhpProject coberturaFixtureIn(Path dir, String root) throws IOException {
        final PhpProject project = fixtureSourcesIn(dir);
        project.writeCoberturaReport(template("cobertura.xml.template", root));
        return project;
    }

    private static PhpProject fixtureSourcesIn(Path dir) throws IOException {
        final PhpProject project = at(dir);
        for (String path : FIXTURE_SOURCES) {
            project.file(path, resource("/php/" + path));
        }
        return project;
    }

    private static String template(String name, String root) throws IOException {
        return new String(resource("/php/" + name), StandardCharsets.UTF_8).replace("${root}", root);
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream stream = PhpProject.class.getResourceAsStream(name)) {
            return stream.readAllBytes();
        }
    }

    public static String stmt(int line, long count) {
        return "<line num=\"%d\" type=\"stmt\" count=\"%d\"/>".formatted(line, count);
    }

    public static String cond(int line, long count, long truecount, long falsecount) {
        return "<line num=\"%d\" type=\"cond\" count=\"%d\" truecount=\"%d\" falsecount=\"%d\"/>"
                .formatted(line, count, truecount, falsecount);
    }

    public static String method(int line, String name, long count) {
        return ("<line num=\"%d\" type=\"method\" name=\"%s\" visibility=\"public\" complexity=\"1\" crap=\"1\" "
                + "count=\"%d\"/>").formatted(line, name, count);
    }

    public PhpProject file(String path, String source) throws IOException {
        return file(path, source.getBytes(StandardCharsets.UTF_8));
    }

    public PhpProject file(String path, byte[] source) throws IOException {
        current = dir.resolve(path);
        Files.createDirectories(current.getParent());
        Files.write(current, source);
        return this;
    }

    public PhpProject clover(String... lines) {
        return cloverNamed(current.toAbsolutePath().toString(), lines);
    }

    public PhpProject cloverNamed(String name, String... lines) {
        files.add("<file name=\"%s\">%s</file>".formatted(name, String.join("", lines)));
        return this;
    }

    public PhpProject cloverInPackage(String... lines) {
        files.add("<package name=\"App\"><file name=\"%s\">%s</file></package>".formatted(
                current.toAbsolutePath(), String.join("", lines)));
        return this;
    }

    public PhpProject base(Path directory) {
        baseDirectory = directory;
        return this;
    }

    public PhpProject coverage(CoverageKind coverageKind) {
        kind = coverageKind;
        return this;
    }

    public PhpProject cobertura(String... coberturaClasses) {
        classes.addAll(List.of(coberturaClasses));
        return this;
    }

    public Path report() {
        return dir.resolve("build/clover.xml");
    }

    public Path coberturaReport() {
        return dir.resolve("build/cobertura.xml");
    }

    public Path writeCobertura() throws IOException {
        return writeCobertura(CoberturaXml.sources(dir.toString()));
    }

    public Path writeCobertura(String sources) throws IOException {
        return writeCoberturaReport(CoberturaXml.document(sources, classes));
    }

    public Path writeCoberturaReport(String content) throws IOException {
        Files.createDirectories(coberturaReport().getParent());
        return Files.writeString(coberturaReport(), content, StandardCharsets.UTF_8);
    }

    public ScoringResult scoreCobertura(double threshold) throws IOException, InvalidInput {
        return scoreReports(threshold, writeCobertura());
    }

    public Path writeReportNamed(String name) throws IOException {
        final Path report = report().resolveSibling(name);
        Files.createDirectories(report.getParent());
        Files.writeString(report, document(), StandardCharsets.UTF_8);
        files.clear();
        return report;
    }

    public Path writeReport() throws IOException {
        return writeReport(document());
    }

    private String document() {
        return Stream.concat(Stream.of(REPORT_HEAD), Stream.concat(files.stream(), Stream.of(REPORT_TAIL)))
                .collect(Collectors.joining());
    }

    public Path writeReport(String content) throws IOException {
        Files.createDirectories(report().getParent());
        return Files.writeString(report(), content, StandardCharsets.UTF_8);
    }

    public ScoringResult score(double threshold) throws IOException, InvalidInput {
        return scoreReports(threshold, writeReport());
    }

    public ScoringResult scoreReports(double threshold, Path... reports) throws InvalidInput {
        return scoreReportsFrom(List.of(), threshold, reports);
    }

    public ScoringResult scoreReportsFrom(List<Path> sourceRoots, double threshold, Path... reports)
            throws InvalidInput {
        return scoreReportsFiltered(new ClassFilter(List.of(), List.of()), sourceRoots, threshold, reports);
    }

    public ScoringResult scoreReportsFiltered(ClassFilter filter, double threshold, Path... reports)
            throws InvalidInput {
        return scoreReportsFiltered(filter, List.of(), threshold, reports);
    }

    public ScoringResult scoreReportsFiltered(ClassFilter filter, List<Path> sourceRoots, double threshold,
            Path... reports) throws InvalidInput {
        return ScoringFactory.sourceScoring().score(new SourceScoringRequest(List.of(reports), sourceRoots,
                threshold, kind, filter, baseDirectory));
    }
}
