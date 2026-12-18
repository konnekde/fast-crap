package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.modules.scoring.internal.FunctionLister;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;

/**
 * A small JavaScript project in a temporary directory: sources written as given, one hand-written
 * {@code coverage-final.json} in Istanbul's layout naming them by absolute path, scored through
 * {@code ScoringFactory.sourceScoring()}. Columns are 0-based, as Istanbul writes them.
 */
public final class IstanbulProject {

    public static final String THIN_SOURCE = "function one() { return 1; }\n";

    public static final List<Hit> THIN_COVERAGE = List.of(stmt(1, 17, 1), call(1, 9, 1));

    public static final String THIN_TYPESCRIPT_SOURCE = "function one(): number { return 1; }\n";

    public static final List<Hit> THIN_TYPESCRIPT_COVERAGE = List.of(stmt(1, 25, 1), call(1, 9, 1));

    private static final List<String> FIXTURE_SOURCES = List.of("src/cart.js", "src/format.js");

    private static final List<String> TYPESCRIPT_FIXTURE_SOURCES =
            List.of("src/cart.ts", "src/format.ts", "src/shape.ts");

    private static final List<String> NYC_FIXTURE_SOURCES = List.of("src/shapes.js");

    private static final List<String> REACT_FIXTURE_SOURCES = List.of("src/Menu.tsx", "src/List.tsx", "src/Badges.jsx");

    private static final List<String> VUE_FIXTURE_SOURCES = List.of("src/Counter.vue", "src/Picker.vue");

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path dir;

    private final Map<String, Object> entries = new LinkedHashMap<>();

    private final List<String> classes = new ArrayList<>();

    private CoverageKind kind = CoverageKind.INSTRUCTION;

    private Path baseDirectory = Path.of("").toAbsolutePath();

    private Path current;

    private IstanbulProject(Path dir) {
        this.dir = dir;
    }

    /** What a coverage file counts: a statement, a function call or the arms of a branch at a position. */
    public sealed interface Hit permits Statement, Call, Branch {
    }

    public record Statement(int line, int column, long count) implements Hit {
    }

    public record Call(int line, int column, long count) implements Hit {
    }

    public record Branch(int line, int column, List<Long> counts) implements Hit {
    }

    public static IstanbulProject at(Path dir) {
        return new IstanbulProject(dir);
    }

    public static IstanbulProject fixtureIn(Path dir) throws IOException {
        return fixtureIn(dir, "javascript", FIXTURE_SOURCES);
    }

    public static IstanbulProject typescriptFixtureIn(Path dir) throws IOException {
        return fixtureIn(dir, "typescript", TYPESCRIPT_FIXTURE_SOURCES);
    }

    public static IstanbulProject nycFixtureIn(Path dir) throws IOException {
        return fixtureIn(dir, "nyc", NYC_FIXTURE_SOURCES);
    }

    public static IstanbulProject reactFixtureIn(Path dir) throws IOException {
        return fixtureIn(dir, "react", REACT_FIXTURE_SOURCES);
    }

    public static IstanbulProject vueFixtureIn(Path dir) throws IOException {
        return fixtureIn(dir, "vue", VUE_FIXTURE_SOURCES);
    }

    public static IstanbulProject cloverFixtureIn(Path dir) throws IOException {
        final IstanbulProject project = fixtureSourcesIn(dir, "javascript", FIXTURE_SOURCES);
        project.writeCloverReport(template("javascript", "clover.xml.template", dir));
        return project;
    }

    public static IstanbulProject coberturaFixtureIn(Path dir) throws IOException {
        final IstanbulProject project = fixtureSourcesIn(dir, "javascript", FIXTURE_SOURCES);
        project.writeCoberturaReport(template("javascript", "cobertura.xml.template", dir));
        return project;
    }

    private static IstanbulProject fixtureIn(Path dir, String resources, List<String> sources) throws IOException {
        final IstanbulProject project = fixtureSourcesIn(dir, resources, sources);
        project.writeReport(template(resources, "coverage-final.json.template", dir));
        return project;
    }

    private static IstanbulProject fixtureSourcesIn(Path dir, String resources, List<String> sources)
            throws IOException {
        final IstanbulProject project = at(dir);
        for (String path : sources) {
            project.file(path, resource("/" + resources + "/" + path));
        }
        return project;
    }

    private static String template(String resources, String name, Path dir) throws IOException {
        return new String(resource("/" + resources + "/" + name), StandardCharsets.UTF_8)
                .replace("${root}", dir.toAbsolutePath().toString());
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream stream = IstanbulProject.class.getResourceAsStream(name)) {
            return stream.readAllBytes();
        }
    }

    public static Hit stmt(int line, int column, long count) {
        return new Statement(line, column, count);
    }

    public static Hit call(int line, int column, long count) {
        return new Call(line, column, count);
    }

    public static Hit branch(int line, int column, Long... counts) {
        return new Branch(line, column, List.of(counts));
    }

    public IstanbulProject file(String path, String source) throws IOException {
        return file(path, source.getBytes(StandardCharsets.UTF_8));
    }

    public IstanbulProject file(String path, byte[] source) throws IOException {
        current = dir.resolve(path);
        Files.createDirectories(current.getParent());
        Files.write(current, source);
        return this;
    }

    public IstanbulProject base(Path directory) {
        baseDirectory = directory;
        return this;
    }

    public IstanbulProject istanbul(List<Hit> hits) {
        return istanbul(hits.toArray(Hit[]::new));
    }

    public IstanbulProject istanbul(Hit... hits) {
        return istanbulNamed(current.toAbsolutePath().toString(), hits);
    }

    public IstanbulProject istanbulNamed(String path, Hit... hits) {
        entries.put(path, entry(path, hits));
        return this;
    }

    private static Map<String, Object> entry(String path, Hit... hits) {
        final Map<String, Object> statementMap = new LinkedHashMap<>();
        final Map<String, Object> statements = new LinkedHashMap<>();
        final Map<String, Object> fnMap = new LinkedHashMap<>();
        final Map<String, Object> calls = new LinkedHashMap<>();
        final Map<String, Object> branchMap = new LinkedHashMap<>();
        final Map<String, Object> branches = new LinkedHashMap<>();
        for (Hit hit : hits) {
            switch (hit) {
                case Statement statement -> {
                    final String key = Integer.toString(statements.size());
                    statementMap.put(key, Map.of("start", position(statement.line(), statement.column()),
                            "end", position(statement.line(), statement.column() + 1)));
                    statements.put(key, statement.count());
                }
                case Call call -> {
                    final String key = Integer.toString(calls.size());
                    final Map<String, Object> range = Map.of("start", position(call.line(), call.column()),
                            "end", position(call.line(), call.column() + 1));
                    fnMap.put(key, Map.of("name", "f" + key, "decl", range, "loc", range, "line", call.line()));
                    calls.put(key, call.count());
                }
                case Branch branch -> {
                    final String key = Integer.toString(branches.size());
                    final Map<String, Object> range = Map.of("start", position(branch.line(), branch.column()),
                            "end", position(branch.line(), branch.column() + 1));
                    branchMap.put(key, Map.of("loc", range, "type", "if",
                            "locations", branch.counts().stream().map(count -> range).toList(),
                            "line", branch.line()));
                    branches.put(key, branch.counts());
                }
            }
        }
        final Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("path", path);
        entry.put("statementMap", statementMap);
        entry.put("s", statements);
        entry.put("fnMap", fnMap);
        entry.put("f", calls);
        entry.put("branchMap", branchMap);
        entry.put("b", branches);
        return entry;
    }

    private static Map<String, Object> position(int line, int column) {
        return Map.of("line", line, "column", column);
    }

    public IstanbulProject coverage(CoverageKind coverageKind) {
        kind = coverageKind;
        return this;
    }

    public IstanbulProject cobertura(String... coberturaClasses) {
        classes.addAll(List.of(coberturaClasses));
        return this;
    }

    public Path report() {
        return dir.resolve("coverage/coverage-final.json");
    }

    public Path cloverReport() {
        return dir.resolve("build/clover.xml");
    }

    public Path writeCloverReport(String content) throws IOException {
        Files.createDirectories(cloverReport().getParent());
        return Files.writeString(cloverReport(), content, StandardCharsets.UTF_8);
    }

    public Path coberturaReport() {
        return dir.resolve("build/cobertura.xml");
    }

    public Path writeCobertura() throws IOException {
        return writeCoberturaReport(CoberturaXml.document(CoberturaXml.sources(dir.toString()), classes));
    }

    public Path writeCoberturaReport(String content) throws IOException {
        Files.createDirectories(coberturaReport().getParent());
        return Files.writeString(coberturaReport(), content, StandardCharsets.UTF_8);
    }

    public ScoringResult scoreCobertura(double threshold) throws IOException, InvalidInput {
        return scoreReports(threshold, writeCobertura());
    }

    public Path writeReport() throws IOException {
        return writeReport(JSON.writeValueAsString(entries));
    }

    public Path writeReportNamed(String name) throws IOException {
        final Path report = report().resolveSibling(name);
        Files.createDirectories(report.getParent());
        Files.writeString(report, JSON.writeValueAsString(entries), StandardCharsets.UTF_8);
        entries.clear();
        return report;
    }

    public Path writeReport(String content) throws IOException {
        return writeReport(content.getBytes(StandardCharsets.UTF_8));
    }

    public Path writeReport(byte[] content) throws IOException {
        Files.createDirectories(report().getParent());
        return Files.write(report(), content);
    }

    public ScoringResult score(double threshold) throws IOException, InvalidInput {
        return scoreReports(threshold, writeReport());
    }

    public ScoringResult scoreReports(double threshold, Path... reports) throws InvalidInput {
        return score(ScoringFactory.sourceScoring(), List.of(), threshold, reports);
    }

    public ScoringResult scoreReportsFrom(List<Path> sourceRoots, double threshold, Path... reports)
            throws InvalidInput {
        return score(ScoringFactory.sourceScoring(), sourceRoots, threshold, reports);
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

    public ScoringResult scoreReportsWithin(Duration parseBudget, double threshold, Path... reports)
            throws InvalidInput {
        return score(ScoringFactory.sourceScoring(parseBudget), List.of(), threshold, reports);
    }

    public ScoringResult scoreReportsThrough(FunctionLister lister, double threshold, Path... reports)
            throws InvalidInput {
        return score(ScoringFactory.sourceScoring(lister), List.of(), threshold, reports);
    }

    private ScoringResult score(SourceScoring scoring, List<Path> sourceRoots, double threshold, Path... reports)
            throws InvalidInput {
        return scoring.score(new SourceScoringRequest(List.of(reports), sourceRoots, threshold, kind,
                new ClassFilter(List.of(), List.of()), baseDirectory));
    }
}
