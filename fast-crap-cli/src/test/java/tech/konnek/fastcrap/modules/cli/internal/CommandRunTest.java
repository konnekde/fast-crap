package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.*;
import tech.konnek.fastcrap.modules.reports.*;
import tech.konnek.fastcrap.modules.scoring.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.junit.jupiter.params.provider.Arguments;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Clock;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static tech.konnek.fastcrap.modules.scoring.CoberturaXml.*;

class CommandRunTest {

    private static final String[] ARGS =
            {"--classes", "target/classes", "--exec", "target/jacoco.exec", "--threshold", "30"};

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(ScoringResult result, String... args) {
        return run(new InMemoryCrapScoring(result), args);
    }

    private int runWithRealFactories(String... args) {
        return CommandRun.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8), ScoringFactory.scoring(),
                ScoringFactory.sourceScoring(), ReportsFactory.reports("dev", Clock.systemUTC()));
    }

    private final InMemoryReports reports = new InMemoryReports(List.of("line one", "line two"));

    private final InMemorySourceScoring sources = new InMemorySourceScoring(resultWithMethodsAboveTheThreshold(0));

    private int run(InMemoryCrapScoring scoring, String... args) {
        return run(scoring, sources, args);
    }

    private int run(InMemorySourceScoring sourceScoring, String... args) {
        return run(new InMemoryCrapScoring(resultWithMethodsAboveTheThreshold(0)), sourceScoring, args);
    }

    private int run(InMemoryCrapScoring scoring, InMemorySourceScoring sourceScoring, String... args) {
        return CommandRun.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8), scoring, sourceScoring, reports);
    }

    private static ScoringResult resultWithMethodsAboveTheThreshold(int above) {
        return new ScoringResult(List.of(), new Summary(10, above, 0.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION),
                List.of());
    }

    @Test
    void nothing_above_the_threshold_exits_zero_and_prints_the_console_lines() {
        final int exit = run(resultWithMethodsAboveTheThreshold(0), ARGS);

        assertEquals(0, exit);
        assertEquals("line one%nline two%n".formatted(), out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void a_coverage_report_reaches_the_source_scoring() {
        final InMemorySourceScoring scoring = new InMemorySourceScoring(resultWithMethodsAboveTheThreshold(1));

        final int exit = run(scoring, "--coverage-report", "r.xml", "--threshold", "30");

        assertEquals(1, exit);
        assertEquals(List.of(List.of(Path.of("r.xml"))),
                scoring.requests().stream().map(SourceScoringRequest::coverageReports).toList());
        assertEquals(List.of(30.0), scoring.requests().stream().map(SourceScoringRequest::threshold).toList());
        assertEquals("line one%nline two%n".formatted(), out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void every_coverage_report_reaches_the_source_scoring_in_order() {
        final InMemorySourceScoring scoring = new InMemorySourceScoring(resultWithMethodsAboveTheThreshold(0));

        run(scoring, "--coverage-report", "b.xml", "--coverage-report", "a.xml", "--threshold", "30");

        assertEquals(List.of(List.of(Path.of("b.xml"), Path.of("a.xml"))),
                scoring.requests().stream().map(SourceScoringRequest::coverageReports).toList());
    }

    @Test
    void a_sources_directory_reaches_the_source_scoring(@TempDir Path dir) {
        final InMemorySourceScoring scoring = new InMemorySourceScoring(resultWithMethodsAboveTheThreshold(0));

        run(scoring, "--coverage-report", dir.resolve("r.xml").toString(), "--sources", dir.toString(), "--threshold",
                "30");

        assertEquals(List.of(List.of(dir)),
                scoring.requests().stream().map(SourceScoringRequest::sourceRoots).toList());
    }

    @Test
    void every_sources_directory_reaches_the_source_scoring_in_order(@TempDir Path dir) throws Exception {
        final InMemorySourceScoring scoring = new InMemorySourceScoring(resultWithMethodsAboveTheThreshold(0));

        run(scoring, "--coverage-report", "r.xml", "--sources", Files.createDirectory(dir.resolve("b")).toString(),
                "--sources", Files.createDirectory(dir.resolve("a")).toString(), "--threshold", "30");

        assertEquals(List.of(List.of(dir.resolve("b"), dir.resolve("a"))),
                scoring.requests().stream().map(SourceScoringRequest::sourceRoots).toList());
    }

    @Test
    void include_and_exclude_in_a_report_run_reach_the_source_scoring() {
        final InMemorySourceScoring scoring = new InMemorySourceScoring(resultWithMethodsAboveTheThreshold(0));

        run(scoring, "--coverage-report", "r.xml", "--threshold", "30", "--include", "src/**", "--exclude",
                "**/generated/**");

        assertEquals(List.of(new ClassFilter(List.of("src/**"), List.of("**/generated/**"))),
                scoring.requests().stream().map(SourceScoringRequest::filter).toList());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("notDirectories")
    void a_sources_value_that_is_not_a_directory_is_refused_and_nothing_is_scored(String label, String value) {
        final int exit = run(sources, "--coverage-report", "r.xml", "--sources", value, "--threshold", "30");

        assertEquals(2, exit);
        assertEquals("fast-crap: --sources " + value + " is not a directory\n", text(err));
        assertEquals("", text(out));
        assertEquals(List.of(), sources.requests());
        assertEquals(List.of(), reports.written());
    }

    static Stream<Arguments> notDirectories() {
        return Stream.of(
                Arguments.of("a directory that does not exist", "src2"),
                Arguments.of("a file", "pom.xml"));
    }

    @Test
    void a_relative_sources_directory_reaches_the_source_scoring_as_given() throws Exception {
        final Path relative = Files.createTempDirectory(Path.of("target"), "relative-sources");
        final InMemorySourceScoring scoring = new InMemorySourceScoring(resultWithMethodsAboveTheThreshold(0));

        run(scoring, "--coverage-report", "r.xml", "--sources", relative.toString(), "--threshold", "30");

        assertEquals(List.of(List.of(relative)),
                scoring.requests().stream().map(SourceScoringRequest::sourceRoots).toList());
    }

    @Test
    void the_working_directory_reaches_the_source_scoring_as_the_base() {
        run(sources, "--coverage-report", "r.xml", "--threshold", "30");

        assertEquals(List.of(Path.of("").toAbsolutePath()),
                sources.requests().stream().map(SourceScoringRequest::base).toList());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"src", "src2"})
    void a_sources_directory_with_classes_and_exec_is_refused_before_it_is_looked_at(String value) {
        final InMemoryCrapScoring bytecode = new InMemoryCrapScoring(resultWithMethodsAboveTheThreshold(0));

        final int exit = run(bytecode, sources, "--classes", "c", "--exec", "e", "--threshold", "30", "--sources",
                value);

        assertEquals(2, exit);
        assertEquals("fast-crap: --sources goes with --coverage-report, not with --classes and --exec\n",
                text(err));
        assertEquals("", text(out));
        assertEquals(List.of(), bytecode.requests());
        assertEquals(List.of(), sources.requests());
        assertEquals(List.of(), reports.written());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mixedTargets")
    void a_coverage_report_mixed_with_classes_or_exec_is_refused_with_the_message_only(String label,
            String... flags) {
        final InMemoryCrapScoring bytecode = new InMemoryCrapScoring(resultWithMethodsAboveTheThreshold(0));
        final InMemorySourceScoring source = new InMemorySourceScoring(resultWithMethodsAboveTheThreshold(0));

        final int exit = run(bytecode, source, flags);

        assertEquals(2, exit);
        assertEquals("fast-crap: --coverage-report cannot be combined with --classes or --exec; run fast-crap once "
                + "per target, each with its own --threshold\n", text(err));
        assertEquals("", text(out));
        assertEquals(List.of(), bytecode.requests());
        assertEquals(List.of(), source.requests());
        assertEquals(List.of(), reports.written());
    }

    static Stream<Arguments> mixedTargets() {
        return Stream.of(
                Arguments.of("with --classes", new String[] {"--coverage-report", "r.xml", "--classes", "c",
                    "--threshold", "30"}),
                Arguments.of("with --exec", new String[] {"--coverage-report", "r.xml", "--exec", "e", "--threshold",
                    "30"}),
                Arguments.of("with both", new String[] {"--coverage-report", "r.xml", "--classes", "c", "--exec", "e",
                    "--threshold", "30"}));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("coverageFlags")
    void the_coverage_kind_reaches_the_source_scoring_in_the_request(String label, String[] flags,
            CoverageKind expected) {
        final InMemorySourceScoring scoring = new InMemorySourceScoring(resultWithMethodsAboveTheThreshold(0));

        run(scoring, Stream.concat(Stream.of("--coverage-report", "r.xml", "--threshold", "30"), Stream.of(flags))
                .toArray(String[]::new));

        assertEquals(List.of(expected), scoring.requests().stream().map(SourceScoringRequest::coverage).toList());
    }

    @Test
    void a_report_run_without_a_threshold_is_refused_with_an_example() {
        final int exit = run(sources, "--coverage-report", "r.xml");

        assertEquals(2, exit);
        assertEquals("fast-crap: --threshold is required, e.g. --threshold 30 (crap4j's classic value)\n", text(err));
        assertEquals(List.of(), sources.requests());
    }

    @Test
    void a_report_run_with_a_threshold_of_zero_is_refused() {
        final int exit = run(sources, "--coverage-report", "r.xml", "--threshold", "0");

        assertEquals(2, exit);
        assertEquals("fast-crap: --threshold must be a number above 0, got '0'\n", text(err));
        assertEquals(List.of(), sources.requests());
    }

    private static ScoringResult resultWithTwoWarnings() {
        return new ScoringResult(List.of(), new Summary(10, 1, 0.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION),
                List.of("fast-crap: first warning", "fast-crap: second warning"));
    }

    @Test
    void warnings_are_printed_before_the_header_one_per_line() {
        final ByteArrayOutputStream shared = new ByteArrayOutputStream();
        final PrintStream stream = new PrintStream(shared, true, StandardCharsets.UTF_8);

        CommandRun.run(new String[] {"--coverage-report", "r.xml", "--threshold", "30"}, stream, stream,
                new InMemoryCrapScoring(resultWithMethodsAboveTheThreshold(0)),
                new InMemorySourceScoring(resultWithTwoWarnings()), reports);

        assertEquals("fast-crap: first warning\nfast-crap: second warning\nline one\nline two\n", text(shared));
    }

    @Test
    void warnings_do_not_change_the_exit_code() {
        assertEquals(1, run(new InMemorySourceScoring(resultWithTwoWarnings()), "--coverage-report", "r.xml",
                "--threshold", "30"));
        assertEquals(0, run(new InMemorySourceScoring(new ScoringResult(List.of(),
                new Summary(10, 0, 0.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION), List.of("fast-crap: warning"))),
                "--coverage-report", "r.xml", "--threshold", "30"));
    }

    @Test
    void the_warnings_of_a_refused_run_come_before_its_message() {
        final InMemorySourceScoring refusing = new InMemorySourceScoring(InMemoryCrapScoring.refusing(
                new InvalidInput("fast-crap: no functions to score in r.xml", List.of("fast-crap: a warning"))));

        final int exit = run(refusing, "--coverage-report", "r.xml", "--threshold", "30");

        assertEquals(2, exit);
        assertEquals("fast-crap: a warning\nfast-crap: no functions to score in r.xml\n", text(err));
        assertEquals("", text(out));
    }

    @Test
    void a_directory_and_a_jar_reach_the_scoring_in_one_request() {
        final InMemoryCrapScoring scoring = new InMemoryCrapScoring(resultWithMethodsAboveTheThreshold(0));

        run(scoring, "--classes", "target/classes", "--classes", "lib/order.jar", "--exec", "e", "--threshold", "30");

        assertEquals(List.of(List.of(Path.of("target/classes"), Path.of("lib/order.jar"))),
                scoring.requests().stream().map(ScoringRequest::classLocations).toList());
    }

    @Test
    void every_include_and_exclude_reaches_the_scoring_in_one_filter() {
        final InMemoryCrapScoring scoring = new InMemoryCrapScoring(resultWithMethodsAboveTheThreshold(0));

        run(scoring, "--classes", "c", "--exec", "e", "--threshold", "30", "--include", "com.example.**",
                "--include", "org.sample.*", "--exclude", "**.generated.**", "--exclude", "com.example.Old");

        assertEquals(List.of(new ClassFilter(List.of("com.example.**", "org.sample.*"),
                        List.of("**.generated.**", "com.example.Old"))),
                scoring.requests().stream().map(ScoringRequest::filter).toList());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("coverageFlags")
    void the_coverage_kind_reaches_the_scoring_in_the_request(String label, String[] flags, CoverageKind expected) {
        assertEquals(List.of(expected), coverageKindsRequestedWith(flags));
    }

    @Test
    @ExtendWith(RestoresDefaultLocale.class)
    void the_coverage_kind_is_read_ignoring_case_under_the_turkish_locale() {
        Locale.setDefault(Locale.forLanguageTag("tr"));

        assertEquals(List.of(CoverageKind.LINE), coverageKindsRequestedWith("--coverage", "line"));
    }

    private List<CoverageKind> coverageKindsRequestedWith(String... flags) {
        final InMemoryCrapScoring scoring = new InMemoryCrapScoring(resultWithMethodsAboveTheThreshold(0));

        run(scoring, Stream.concat(Stream.of(ARGS), Stream.of(flags)).toArray(String[]::new));

        return scoring.requests().stream().map(ScoringRequest::coverage).toList();
    }

    static Stream<Arguments> coverageFlags() {
        return Stream.of(
                Arguments.of("--coverage branch", new String[] {"--coverage", "branch"}, CoverageKind.BRANCH),
                Arguments.of("--coverage Line, case ignored", new String[] {"--coverage", "Line"},
                        CoverageKind.LINE),
                Arguments.of("no --coverage", new String[] {}, CoverageKind.INSTRUCTION));
    }

    @Test
    void without_html_the_default_file_is_handed_to_the_reports() {
        run(resultWithMethodsAboveTheThreshold(0), ARGS);

        assertEquals(List.of(Optional.of(Path.of("target/reports/fast-crap/index.html"))),
                reports.written().stream().map(ReportFiles::html).toList());
    }

    @Test
    void a_report_that_cannot_be_written_follows_the_summary_and_exits_two() {
        final Path file = Path.of("target", "reports", "fast-crap", "index.html");
        final IOException cause = new IOException("disk full");
        final InMemoryReports failing =
                new InMemoryReports(List.of("line one", "line two"), new ReportNotWritten(file, cause));

        final int exit = CommandRun.run(ARGS, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8),
                new InMemoryCrapScoring(resultWithMethodsAboveTheThreshold(0)), sources, failing);

        assertEquals(2, exit);
        assertEquals("line one\nline two\n", text(out));
        assertEquals("fast-crap: cannot write " + file + " (" + cause + ")\n", text(err));
    }

    @Test
    void an_html_path_is_handed_to_the_reports() {
        run(resultWithMethodsAboveTheThreshold(0), "--classes", "c", "--exec", "e", "--threshold", "30", "--html",
                "out/x.html");

        assertEquals(List.of(Optional.of(Path.of("out/x.html"))),
                reports.written().stream().map(ReportFiles::html).toList());
    }

    @Test
    void a_json_path_is_handed_to_the_reports() {
        run(resultWithMethodsAboveTheThreshold(0), "--classes", "c", "--exec", "e", "--threshold", "30", "--json",
                "out/s.json");

        assertEquals(List.of(Optional.of(Path.of("out/s.json"))),
                reports.written().stream().map(ReportFiles::json).toList());
    }

    @Test
    void an_xml_path_is_handed_to_the_reports() {
        run(resultWithMethodsAboveTheThreshold(0), "--classes", "c", "--exec", "e", "--threshold", "30", "--xml",
                "out/r.xml");

        assertEquals(List.of(Optional.of(Path.of("out/r.xml"))),
                reports.written().stream().map(ReportFiles::xml).toList());
    }

    @Test
    void without_xml_no_file_is_handed_to_the_reports() {
        run(resultWithMethodsAboveTheThreshold(0), ARGS);

        assertEquals(List.of(Optional.empty()), reports.written().stream().map(ReportFiles::xml).toList());
    }

    @Test
    void the_class_locations_are_handed_to_the_reports() {
        run(resultWithMethodsAboveTheThreshold(0), "--classes", "target/classes", "--classes", "lib/order.jar",
                "--exec", "e", "--threshold", "30");

        assertEquals(List.of(List.of(Path.of("target/classes"), Path.of("lib/order.jar"))),
                reports.written().stream().map(ReportFiles::classLocations).toList());
    }

    @Test
    void the_working_directorys_name_is_handed_to_the_reports_as_the_project_name() {
        run(resultWithMethodsAboveTheThreshold(0), ARGS);

        assertEquals(List.of(Path.of(System.getProperty("user.dir")).getFileName().toString()),
                reports.written().stream().map(ReportFiles::projectName).toList());
    }

    @Test
    void without_json_no_file_is_handed_to_the_reports() {
        run(resultWithMethodsAboveTheThreshold(0), ARGS);

        assertEquals(List.of(Optional.empty()), reports.written().stream().map(ReportFiles::json).toList());
    }

    @Test
    void end_to_end_a_fixture_with_nothing_above_the_threshold_exits_zero(@TempDir Path dir) throws Exception {
        final FixtureBuild build = FixtureBuild.compile(dir, "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1);
        final Path html = dir.resolve("x.html");

        final int exit = runWithRealFactories("--classes", build.classes().toString(), "--exec",
                build.exec().toString(), "--threshold", "1000", "--html", html.toString());

        assertEquals(0, exit);
        assertEquals(("fast-crap dev -- coverage: instruction, threshold: 1000.0%n"
                + "Scored 3 methods: 0 above the threshold (0.0%%), highest 2.0, CRAP load 0.0%n"
                + "HTML report: " + html + "%n"
                + "OK: no method above the threshold 1000.0%n").formatted(), out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void end_to_end_the_html_file_lists_the_fixtures_method(@TempDir Path dir) throws Exception {
        final FixtureBuild build = FixtureBuild.compile(dir, "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1);
        final Path html = dir.resolve("x.html");

        runWithRealFactories("--classes", build.classes().toString(), "--exec", build.exec().toString(),
                "--threshold", "1000", "--html", html.toString());

        assertTrue(Files.readString(html, StandardCharsets.UTF_8).contains("com.example.Tiny#neverRun(int)"));
    }

    @Test
    void end_to_end_the_json_file_lists_the_fixtures_method(@TempDir Path dir) throws Exception {
        final FixtureBuild build = FixtureBuild.compile(dir, "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1);
        final Path json = dir.resolve("s.json");

        runWithRealFactories("--classes", build.classes().toString(), "--exec", build.exec().toString(),
                "--threshold", "1000", "--html", dir.resolve("x.html").toString(), "--json", json.toString());

        assertTrue(Files.readString(json, StandardCharsets.UTF_8)
                .contains("\"display_name\": \"com.example.Tiny#neverRun(int)\""));
    }

    @Test
    void end_to_end_the_xml_file_lists_the_fixtures_method(@TempDir Path dir) throws Exception {
        final FixtureBuild build = FixtureBuild.compile(dir, "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1);
        final Path xml = dir.resolve("r.xml");

        runWithRealFactories("--classes", build.classes().toString(), "--exec", build.exec().toString(),
                "--threshold", "1000", "--html", dir.resolve("x.html").toString(), "--xml", xml.toString());

        assertTrue(Files.readString(xml, StandardCharsets.UTF_8).contains("<fullMethod>neverRun(int)</fullMethod>"));
    }

    @Test
    void end_to_end_one_php_method_exits_zero(@TempDir Path dir) throws Exception {
        final Path report = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).writeReport();

        final int exit = runWithRealFactories("--coverage-report", report.toString(), "--threshold", "30", "--html",
                dir.resolve("x.html").toString());

        assertEquals(0, exit);
        assertTrue(text(out).contains("Scored 1 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0"));
        assertEquals("", text(err));
    }

    @Test
    void end_to_end_one_php_method_from_a_cobertura_report_exits_zero_with_the_warning(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)));
        final Path report = project.writeCobertura();

        final int exit = runWithRealFactories("--coverage-report", report.toString(), "--threshold", "30", "--html",
                dir.resolve("x.html").toString());

        assertEquals(0, exit);
        assertTrue(text(out).contains("Scored 1 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0"));
        assertEquals(lineCoverageWarning(report) + "\n", text(err));
    }

    @Test
    void end_to_end_the_php_cobertura_fixture_by_branch_warns_that_it_has_no_branch_coverage(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.coberturaFixtureIn(dir);

        final int exit = runWithRealFactories("--coverage-report", project.coberturaReport().toString(),
                "--threshold", "5", "--coverage", "branch", "--html", dir.resolve("x.html").toString());

        assertEquals(1, exit);
        assertEquals("fast-crap: %s has no branch coverage; its functions score 100%% if called, else 0%%\n"
                .formatted(project.coberturaReport()), text(err));
    }

    @Test
    void end_to_end_one_javascript_function_exits_zero(@TempDir Path dir) throws Exception {
        final Path report = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).writeReport();

        final int exit = runWithRealFactories("--coverage-report", report.toString(), "--threshold", "30", "--html",
                dir.resolve("x.html").toString());

        assertEquals(0, exit);
        assertTrue(text(out).contains("Scored 1 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0"));
        assertEquals("", text(err));
    }

    @Test
    void end_to_end_one_jsx_component_exits_zero(@TempDir Path dir) throws Exception {
        final Path report = IstanbulProject.at(dir).file("src/one.jsx", "function One() { return <div/>; }\n")
                .istanbul(IstanbulProject.THIN_COVERAGE).writeReport();

        final int exit = runWithRealFactories("--coverage-report", report.toString(), "--threshold", "30", "--html",
                dir.resolve("x.html").toString());

        assertEquals(0, exit);
        assertTrue(text(out).contains("Scored 1 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0"));
        assertEquals("", text(err));
    }

    @Test
    void end_to_end_one_typescript_function_exits_zero(@TempDir Path dir) throws Exception {
        final Path report = IstanbulProject.at(dir).file("src/one.ts", IstanbulProject.THIN_TYPESCRIPT_SOURCE)
                .istanbul(IstanbulProject.THIN_TYPESCRIPT_COVERAGE).writeReport();

        final int exit = runWithRealFactories("--coverage-report", report.toString(), "--threshold", "30", "--html",
                dir.resolve("x.html").toString());

        assertEquals(0, exit);
        assertTrue(text(out).contains("Scored 1 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0"));
        assertEquals("", text(err));
    }

    @Test
    void end_to_end_the_javascript_fixture_exits_one_with_the_summary_on_the_output_stream(@TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.fixtureIn(dir);

        final int exit = runWithRealFactories("--coverage-report", project.report().toString(), "--threshold", "5",
                "--html", dir.resolve("x.html").toString());

        assertEquals(1, exit);
        assertTrue(text(out).contains("Scored 9 methods: 1 above the threshold (11.1%), highest 12.0, CRAP load 3.6"));
        assertEquals("", text(err));
    }

    @Test
    void end_to_end_the_javascript_fixture_by_branch_scores_format_price_half_covered(@TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.fixtureIn(dir);

        final int exit = runWithRealFactories("--coverage-report", project.report().toString(), "--threshold", "2.4",
                "--coverage", "branch", "--html", dir.resolve("x.html").toString());

        assertEquals(1, exit);
        assertTrue(text(out).startsWith("fast-crap dev -- coverage: branch, threshold: 2.4\n"), text(out));
        assertTrue(text(out).contains("Scored 9 methods: 4 above the threshold (44.4%), highest 12.0, CRAP load 8.6"),
                text(out));
        assertEquals("", text(err));
    }

    @Test
    void end_to_end_the_javascript_fixture_with_one_file_excluded(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.fixtureIn(dir);

        final int exit = runWithRealFactories("--coverage-report", project.report().toString(), "--threshold", "5",
                "--exclude", "**/src/format.js", "--html", dir.resolve("x.html").toString());

        assertEquals(1, exit);
        assertTrue(text(out).contains("Scored 7 methods: 1 above the threshold (14.3%), highest 12.0, CRAP load 3.6"),
                text(out));
        assertEquals("", text(err));
    }

    @Test
    void end_to_end_the_xml_file_splits_a_javascript_row_into_its_file_and_class(@TempDir Path dir)
            throws Exception {
        final IstanbulProject project = IstanbulProject.fixtureIn(dir);
        final Path xml = dir.resolve("r.xml");

        runWithRealFactories("--coverage-report", project.report().toString(), "--threshold", "5", "--html",
                dir.resolve("x.html").toString(), "--xml", xml.toString());

        final String written = Files.readString(xml, StandardCharsets.UTF_8);
        assertTrue(written.contains("<package>" + dir + "/src/cart.js</package>"));
        assertTrue(written.contains("<className>Cart</className>"));
        assertTrue(written.contains("<classDirectory>" + project.report() + "</classDirectory>"));
    }

    @Test
    void end_to_end_a_malformed_istanbul_report_exits_two_and_writes_no_html(@TempDir Path dir) throws Exception {
        final IstanbulProject project = IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE);
        final Path report = project.writeReport("{\"" + dir + "/src/one.js\":{\"statementMap\":{\"0\":{\"start\":"
                + "{\"line\":1,\"column\":17}}},\"s\":{\"0\":\"x\"}}}");
        final Path html = dir.resolve("x.html");

        final int exit = runWithRealFactories("--coverage-report", report.toString(), "--threshold", "5", "--html",
                html.toString());

        assertEquals(2, exit);
        assertEquals("fast-crap: cannot read " + report + " (s 0 is not a whole number of at least 0)\n",
                text(err));
        assertEquals("", text(out));
        assertFalse(Files.exists(html));
    }

    @Test
    void end_to_end_a_missing_vue_entry_exits_two(@TempDir Path dir) throws Exception {
        final String gone = dir.toAbsolutePath() + "/src/Gone.vue";
        final Path report = IstanbulProject.at(dir).istanbulNamed(gone, IstanbulProject.stmt(1, 0, 1))
                .writeReport();

        final int exit = runWithRealFactories("--coverage-report", report.toString(), "--threshold", "30", "--html",
                dir.resolve("x.html").toString());

        assertEquals(2, exit);
        assertEquals("fast-crap: " + report + " names " + gone + ", which does not exist; give --sources <dir> "
                + "when the tests ran elsewhere\n", text(err));
    }

    private static final String PHP_FIXTURE_OUT = """
            fast-crap dev -- coverage: instruction, threshold: 5.0
            Scored 8 methods: 3 above the threshold (37.5%%), highest 50.0, CRAP load 15.2

               CRAP   CC  COVERAGE  METHOD
               50.0    0      0.0%%  %1$s (not parsed)
                6.0    4     50.0%%  App\\Service\\Parser::parse
                6.0    2      0.0%%  App\\format_price

            HTML report: %2$s
            FAILED: 3 methods above the threshold 5.0
            """;

    private static String phpFixtureWarning(String broken) {
        return "fast-crap: cannot parse " + broken + ":2:9 (no viable alternative at input '$abcd = ;'); "
                + "scored as 10 x the threshold -- exclude it with --exclude\n";
    }

    @Test
    void end_to_end_the_php_fixture_prints_the_mock_up_with_the_warning_on_the_error_stream(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.fixtureIn(dir);
        final Path html = dir.resolve("x.html");
        final String broken = dir.toAbsolutePath() + "/src/Broken.php";

        final int exit = runWithRealFactories("--coverage-report", project.report().toString(), "--threshold", "5",
                "--html", html.toString());

        assertEquals(1, exit);
        assertEquals(PHP_FIXTURE_OUT.formatted(broken, html), text(out));
        assertEquals(phpFixtureWarning(broken), text(err));
    }

    @Test
    void end_to_end_the_php_fixture_from_a_container_is_scored_from_the_sources(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.fixtureIn(dir, "/does-not-exist/app");
        final Path html = dir.resolve("x.html");
        final String broken = dir.toAbsolutePath() + "/src/Broken.php";

        final int exit = runWithRealFactories("--coverage-report", project.report().toString(), "--sources",
                dir.toString(), "--threshold", "5", "--html", html.toString());

        assertEquals(1, exit);
        assertEquals(PHP_FIXTURE_OUT.formatted(broken, html), text(out));
        assertEquals(phpFixtureWarning(broken), text(err));
    }

    @Test
    void end_to_end_the_xml_file_splits_a_php_class_into_its_namespace_and_name(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.fixtureIn(dir);
        final Path xml = dir.resolve("r.xml");

        runWithRealFactories("--coverage-report", project.report().toString(), "--threshold", "5", "--html",
                dir.resolve("x.html").toString(), "--xml", xml.toString());

        final String written = Files.readString(xml, StandardCharsets.UTF_8);
        assertTrue(written.contains("<package>App\\Service</package>"));
        assertTrue(written.contains("<className>Parser</className>"));
        assertTrue(written.contains("<classDirectory>" + project.report() + "</classDirectory>"));
    }

    @Test
    void end_to_end_the_json_file_gives_a_php_row_no_descriptor(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.fixtureIn(dir);
        final Path json = dir.resolve("s.json");

        runWithRealFactories("--coverage-report", project.report().toString(), "--threshold", "5", "--html",
                dir.resolve("x.html").toString(), "--json", json.toString());

        final String written = Files.readString(json, StandardCharsets.UTF_8);
        assertTrue(written.contains("\"display_name\": \"App\\\\Service\\\\Parser::parse\""));
        assertTrue(written.contains("\"descriptor\": \"\""));
    }

    @Test
    void end_to_end_a_missing_coverage_report_exits_two_with_nothing_on_the_output_stream(@TempDir Path dir) {
        final Path missing = dir.resolve("build/clover.xml");
        final Path html = dir.resolve("x.html");

        final int exit = runWithRealFactories("--coverage-report", missing.toString(), "--threshold", "30", "--html",
                html.toString());

        assertEquals(2, exit);
        assertEquals("fast-crap: cannot read " + missing + " (" + missing + ")\n", text(err));
        assertEquals("", text(out));
        assertFalse(Files.exists(html));
    }

    @Test
    void a_method_above_the_threshold_exits_one_and_prints_the_console_lines() {
        final int exit = run(resultWithMethodsAboveTheThreshold(1), ARGS);

        assertEquals(1, exit);
        assertEquals("line one%nline two%n".formatted(), out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void an_input_error_prints_its_message_on_the_error_stream_and_exits_two() {
        final int exit = run(new InMemoryCrapScoring(InMemoryCrapScoring.refusing(
                new InvalidInput("fast-crap: no class files at build/clases"))), ARGS);

        assertEquals(2, exit);
        assertEquals("fast-crap: no class files at build/clases%n".formatted(), err.toString(StandardCharsets.UTF_8));
        assertEquals("", out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void an_unexpected_exception_is_left_to_the_uncaught_exception_handler() {
        final IllegalStateException boom = new IllegalStateException("boom");

        final IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> run(new InMemoryCrapScoring(InMemoryCrapScoring.crashing(boom)), ARGS));

        assertSame(boom, thrown);
        assertEquals("", out.toString(StandardCharsets.UTF_8));
    }

    private static final String USAGE = """
            Usage: fast-crap --classes <dir or jar> --exec <file> --threshold <number>
                   fast-crap --coverage-report <file> --threshold <number>
              --classes <dir or jar>    compiled classes to score; repeatable
              --exec <file>             JaCoCo coverage file; repeatable, merged
              --coverage-report <file>  Clover XML, Cobertura XML or Istanbul JSON coverage report; \
            repeatable, counts added up
              --sources <dir>           where the sources are when the report's paths do not exist here; repeatable
              --threshold <number>      CRAP score above which a method fails; required, above 0
              --html <file>             HTML report path; default target/reports/fast-crap/index.html
              --json <file>             JSON report path; not written unless named
              --xml <file>              crap4j XML report path; not written unless named
              --include <glob>          score only classes or files matching the glob; repeatable
              --exclude <glob>          leave classes or files matching the glob out; repeatable, wins over --include
              --coverage <kind>         instruction, line or branch; default instruction
              --help                    print this text
            Exit codes: 0 nothing above the threshold, 1 at least one above, 2 wrong input
            """;

    private String text(ByteArrayOutputStream stream) {
        return stream.toString(StandardCharsets.UTF_8).replace(System.lineSeparator(), "\n");
    }

    @Test
    void a_missing_threshold_is_refused_with_an_example() {
        final int exit = run(resultWithMethodsAboveTheThreshold(0), "--classes", "c", "--exec", "e");

        assertEquals(2, exit);
        assertEquals("fast-crap: --threshold is required, e.g. --threshold 30 (crap4j's classic value)\n", text(err));
        assertEquals("", text(out));
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"abc", "0", "-1", "NaN"})
    void a_threshold_that_is_not_a_number_above_zero_is_refused(String value) {
        final int exit = run(resultWithMethodsAboveTheThreshold(0), "--classes", "c", "--exec", "e", "--threshold",
                value);

        assertEquals(2, exit);
        assertEquals("fast-crap: --threshold must be a number above 0, got '" + value + "'\n", text(err));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("argumentsThatNeedUsage")
    void arguments_that_cannot_be_used_print_the_usage_and_exit_two(String label, String message, String... args) {
        final int exit = run(resultWithMethodsAboveTheThreshold(0), args);

        assertEquals(2, exit);
        assertEquals(message + USAGE, text(err));
        assertEquals("", text(out));
    }

    static Stream<Arguments> argumentsThatNeedUsage() {
        return Stream.of(
                Arguments.of("an unknown flag", "", new String[] {"--bogus"}),
                Arguments.of("neither --coverage-report nor --classes and --exec", "",
                        new String[] {"--threshold", "30"}),
                Arguments.of("--coverage-report without a value", "fast-crap: --coverage-report needs a value\n",
                        new String[] {"--threshold", "30", "--coverage-report"}),
                Arguments.of("--classes missing", "", new String[] {"--exec", "e", "--threshold", "30"}),
                Arguments.of("--exec missing", "", new String[] {"--classes", "c", "--threshold", "30"}),
                Arguments.of("--sources without a value", "fast-crap: --sources needs a value\n",
                        new String[] {"--coverage-report", "r.xml", "--threshold", "30", "--sources"}),
                Arguments.of("--sources with an empty value", "fast-crap: --sources needs a value\n",
                        new String[] {"--coverage-report", "r.xml", "--threshold", "30", "--sources", ""}),
                Arguments.of("--include with an empty value in a report run", "fast-crap: --include needs a value\n",
                        new String[] {"--coverage-report", "r.xml", "--threshold", "30", "--include", ""}),
                Arguments.of("--exclude with an empty value in a report run", "fast-crap: --exclude needs a value\n",
                        new String[] {"--coverage-report", "r.xml", "--threshold", "30", "--exclude", ""}),
                Arguments.of("--include with an empty value in a bytecode run", "fast-crap: --include needs a value\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--include", ""}),
                Arguments.of("--exclude with an empty value in a bytecode run", "fast-crap: --exclude needs a value\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--exclude", ""}),
                Arguments.of("--threshold twice", "fast-crap: --threshold given twice\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--threshold", "40"}),
                Arguments.of("--threshold without a value", "fast-crap: --threshold needs a value\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold"}),
                Arguments.of("--html twice", "fast-crap: --html given twice\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--html", "a.html",
                            "--html", "b.html"}),
                Arguments.of("--html without a value", "fast-crap: --html needs a value\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--html"}),
                Arguments.of("--json twice", "fast-crap: --json given twice\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--json", "a.json",
                            "--json", "b.json"}),
                Arguments.of("--json without a value", "fast-crap: --json needs a value\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--json"}),
                Arguments.of("--xml twice", "fast-crap: --xml given twice\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--xml", "a.xml",
                            "--xml", "b.xml"}),
                Arguments.of("--xml without a value", "fast-crap: --xml needs a value\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--xml"}),
                Arguments.of("--coverage lines", "",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--coverage", "lines"}),
                Arguments.of("--coverage twice", "fast-crap: --coverage given twice\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--coverage", "line",
                            "--coverage", "branch"}),
                Arguments.of("--coverage without a value", "fast-crap: --coverage needs a value\n",
                        new String[] {"--classes", "c", "--exec", "e", "--threshold", "30", "--coverage"}),
                Arguments.of("--classes without a value", "fast-crap: --classes needs a value\n",
                        new String[] {"--exec", "e", "--threshold", "30", "--classes"}),
                Arguments.of("--exec without a value", "fast-crap: --exec needs a value\n",
                        new String[] {"--classes", "c", "--threshold", "30", "--exec"}));
    }

    @Test
    void help_prints_the_usage_on_the_output_stream_and_exits_zero() {
        final int exit = run(resultWithMethodsAboveTheThreshold(0), "--help");

        assertEquals(0, exit);
        assertEquals(USAGE, text(out));
        assertEquals("", text(err));
    }

    @Test
    void end_to_end_every_classes_and_exec_value_reaches_the_scoring(@TempDir Path dir) throws Exception {
        final FixtureBuild tiny = FixtureBuild.compile(dir.resolve("tiny"), "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1);
        final FixtureBuild alpha = FixtureBuild.compile(dir.resolve("alpha"), "staleness/v1/Alpha.java")
                .run("com.example.Alpha", "go");

        final Path html = dir.resolve("x.html");

        final int exit = runWithRealFactories("--classes", tiny.classes().toString(), "--classes",
                alpha.classes().toString(), "--exec", tiny.exec().toString(), "--exec", alpha.exec().toString(),
                "--threshold", "1.5", "--html", html.toString());

        assertEquals(1, exit);
        assertEquals("", text(err));
        assertEquals("""
                fast-crap dev -- coverage: instruction, threshold: 1.5
                Scored 5 methods: 2 above the threshold (40.0%%), highest 2.0, CRAP load 3.3

                   CRAP   CC  COVERAGE  METHOD
                    2.0    1      0.0%%  com.example.Alpha#<init>()
                    2.0    1      0.0%%  com.example.Tiny#neverRun(int)

                HTML report: %s
                FAILED: 2 methods above the threshold 1.5
                """.formatted(html), text(out));
    }

    @Test
    void end_to_end_the_methods_of_a_directory_and_of_a_jar_are_counted_together(@TempDir Path dir)
            throws Exception {
        final FixtureBuild tiny = FixtureBuild.compile(dir.resolve("tiny"), "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1);
        final FixtureBuild alpha = FixtureBuild.compile(dir.resolve("alpha"), "staleness/v1/Alpha.java")
                .run("com.example.Alpha", "go");
        final Path jar = Jars.pack(dir.resolve("lib/alpha.jar"), alpha.classes());

        final int exit = runWithRealFactories("--classes", tiny.classes().toString(), "--classes", jar.toString(),
                "--exec", tiny.exec().toString(), "--exec", alpha.exec().toString(), "--threshold", "1000",
                "--html", dir.resolve("x.html").toString());

        assertEquals(0, exit);
        assertTrue(text(out).contains("Scored 5 methods: 0 above the threshold (0.0%), highest 2.0, CRAP load 0.0"));
    }

    @Test
    void end_to_end_a_missing_exec_file_exits_two_with_nothing_on_the_output_stream(@TempDir Path dir)
            throws Exception {
        final FixtureBuild build = FixtureBuild.compile(dir, "fixtures/Tiny.java");
        final Path missing = dir.resolve("missing.exec");

        final Path html = dir.resolve("x.html");

        final int exit = runWithRealFactories("--classes", build.classes().toString(), "--exec", missing.toString(),
                "--threshold", "30", "--html", html.toString());

        assertEquals(2, exit);
        assertEquals("fast-crap: no coverage file at " + missing + "\n", text(err));
        assertEquals("", text(out));
        assertFalse(Files.exists(html));
    }
}
