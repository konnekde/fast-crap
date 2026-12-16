package tech.konnek.fastcrap.modules.maven.internal;

import tech.konnek.fastcrap.modules.reports.*;
import tech.konnek.fastcrap.modules.scoring.*;

import org.apache.maven.plugin.MojoExecutionException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.junit.jupiter.params.provider.Arguments;

import java.io.IOException;
import java.nio.file.*;
import java.time.Clock;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class PluginRunTest {

    private static final CrapScoring NO_CLASSES_SCORED = request -> {
        throw new AssertionError("classes were scored");
    };

    @TempDir
    private Path base;

    private final RecordingLog log = new RecordingLog();

    @BeforeEach
    void theReportExists() throws IOException {
        Files.createDirectories(base.resolve("coverage"));
        Files.writeString(base.resolve("coverage/a.json"), "{}");
    }

    private Execution reportRun() {
        return Execution.at(base).given("coverageReports", "coverage/a.json");
    }

    private static ScoringResult resultWithWarnings(String... warnings) {
        return new ScoringResult(List.of(), new Summary(0, 0, 0.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION),
                List.of(warnings));
    }

    private Optional<ScoringResult> run(PluginSettings settings, InMemorySourceScoring sourceScoring)
            throws MojoExecutionException {
        return PluginRun.score(settings, NO_CLASSES_SCORED, sourceScoring, log);
    }

    private MojoExecutionException refused(PluginSettings settings, InMemorySourceScoring sourceScoring) {
        return assertThrows(MojoExecutionException.class, () -> run(settings, sourceScoring));
    }

    @Test
    void the_request_carries_reports_sources_threshold_kind_filter_and_base() throws Exception {
        Files.createDirectories(base.resolve("src"));
        Files.createDirectories(base.resolve("lib"));
        Files.writeString(base.resolve("coverage/b.json"), "{}");
        final PluginSettings settings = reportRun().given("coverageReports", "coverage/a.json", "coverage/b.json")
                .given("sources", "src", "lib").threshold(20.0).coverage("Branch").given("includes", "src/**")
                .given("excludes", "**/gen/**").settings();
        final InMemorySourceScoring sourceScoring = new InMemorySourceScoring(resultWithWarnings());

        run(settings, sourceScoring);

        assertEquals(List.of(new SourceScoringRequest(
                List.of(base.resolve("coverage/a.json"), base.resolve("coverage/b.json")),
                List.of(base.resolve("src"), base.resolve("lib")), 20.0, CoverageKind.BRANCH,
                new ClassFilter(List.of("src/**"), List.of("**/gen/**")), base)), sourceScoring.requests());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidValues")
    void an_invalid_value_is_refused_before_anything_is_scored(String label, Double threshold, String coverage,
            String missingCoverage, String message) {
        final InMemorySourceScoring sourceScoring = new InMemorySourceScoring(resultWithWarnings());

        final MojoExecutionException refusal = refused(reportRun().threshold(threshold).coverage(coverage)
                .missingCoverage(missingCoverage).settings(), sourceScoring);

        assertEquals(message, refusal.getMessage());
        assertNull(refusal.getCause());
        assertEquals(List.of(), sourceScoring.requests());
    }

    static Stream<Arguments> invalidValues() {
        return Stream.of(
                Arguments.of("a coverage kind that does not exist", 30.0, "lines", "uncovered",
                        "fast-crap: coverage must be instruction, line or branch, got 'lines'"),
                Arguments.of("a threshold of 0", 0.0, "instruction", "uncovered",
                        "fast-crap: threshold must be a number above 0, got '0'"),
                Arguments.of("a missingCoverage that does not exist", 30.0, "instruction", "bogus",
                        "fast-crap: missingCoverage must be uncovered or skip, got 'bogus'"));
    }

    @ParameterizedTest(name = "{0} packaging")
    @ValueSource(strings = {"jar", "pom"})
    void a_report_execution_is_scored_whatever_the_packaging(String packaging) throws Exception {
        final PluginSettings settings = reportRun().packaging(packaging).settings();

        assertTrue(PluginRun.hasClassesToScore(settings));
        assertTrue(run(settings, new InMemorySourceScoring(resultWithWarnings())).isPresent());
    }

    @Test
    void warnings_are_logged_before_the_console_lines() throws Exception {
        final PluginSettings settings = reportRun().settings();

        final Optional<ScoringResult> scored =
                run(settings, new InMemorySourceScoring(resultWithWarnings("w1", "w2")));
        PluginRun.publish(settings, ReportsFactory.reports(PluginRun.version(), Clock.systemUTC()), scored.get(),
                RunMode.GATE, log);

        assertEquals(List.of("WARN w1", "WARN w2"), log.lines().subList(0, 2));
        assertTrue(log.lines().get(2).startsWith("INFO fast-crap "), log.lines().toString());
    }

    @Test
    void the_warnings_of_a_refusal_are_logged_first_and_the_message_is_the_refusal_alone() {
        final InMemorySourceScoring sourceScoring =
                new InMemorySourceScoring(new InvalidInput("fast-crap: no functions to score", List.of("w1", "w2")));

        assertEquals("fast-crap: no functions to score", refused(reportRun().settings(), sourceScoring).getMessage());
        assertEquals(List.of("WARN w1", "WARN w2"), log.lines());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("textsFromTheScoring")
    void a_refusal_and_its_warnings_use_the_plugin_s_names_and_paths(String label, String text, String shown) {
        final String given = text.replace("{base}", base.toString());
        final InMemorySourceScoring sourceScoring = new InMemorySourceScoring(new InvalidInput(given, List.of(given)));

        final MojoExecutionException refusal = refused(reportRun().settings(), sourceScoring);

        assertEquals(shown, refusal.getMessage());
        assertNull(refusal.getCause());
        assertEquals(List.of("WARN " + shown), log.lines());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("textsFromTheScoring")
    void the_warnings_of_a_result_use_the_plugin_s_names_and_paths(String label, String text, String shown)
            throws Exception {
        run(reportRun().settings(),
                new InMemorySourceScoring(resultWithWarnings(text.replace("{base}", base.toString()))));

        assertEquals(List.of("WARN " + shown), log.lines());
    }

    static Stream<Arguments> textsFromTheScoring() {
        return Stream.of(
                Arguments.of("a path below the module is shown relative to it",
                        "fast-crap: {base}/coverage/a.json is empty; run the tests again",
                        "fast-crap: coverage/a.json is empty; run the tests again"),
                Arguments.of("--sources in the hint is the parameter sources",
                        "fast-crap: a.json names /x/cart.js, which does not exist; give --sources <dir> when the "
                                + "tests ran elsewhere",
                        "fast-crap: a.json names /x/cart.js, which does not exist; give sources <dir> when the "
                                + "tests ran elsewhere"),
                Arguments.of("--sources among the roots is the parameter sources",
                        "fast-crap: a.json names /x/cart.js, which does not exist here or under --sources /a, /b",
                        "fast-crap: a.json names /x/cart.js, which does not exist here or under sources /a, /b"),
                Arguments.of("--exclude is the parameter excludes",
                        "fast-crap: cannot parse src/a.js:2:16 (x); scored as 10 x the threshold -- exclude it with "
                                + "--exclude",
                        "fast-crap: cannot parse src/a.js:2:16 (x); scored as 10 x the threshold -- exclude it with "
                                + "excludes"));
    }

    @ParameterizedTest(name = "coverageReports with {0}")
    @ValueSource(strings = {"classesDirectories", "execFiles"})
    void reports_together_with_classes_or_exec_files_are_refused(String parameter) {
        final InMemorySourceScoring sourceScoring = new InMemorySourceScoring(resultWithWarnings());

        assertEquals("fast-crap: give either classesDirectories/execFiles or coverageReports in one execution; "
                + "add one execution per target, each with its own threshold",
                refused(reportRun().given(parameter, "target/x").given("coverageReports", "coverage/gone.json")
                        .settings(), sourceScoring).getMessage());
        assertEquals(List.of(), sourceScoring.requests());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"gone", "pom.xml"})
    void a_sources_root_that_is_not_a_directory_is_refused(String root) throws Exception {
        Files.writeString(base.resolve("pom.xml"), "<project/>");
        final InMemorySourceScoring sourceScoring = new InMemorySourceScoring(resultWithWarnings());

        assertEquals("fast-crap: sources " + root + " is not a directory",
                refused(reportRun().given("sources", root).settings(), sourceScoring).getMessage());
        assertEquals(List.of(), sourceScoring.requests());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"includes", "excludes", "sources", "coverageReports"})
    void an_empty_entry_is_refused_in_a_report_execution(String parameter) {
        final InMemorySourceScoring sourceScoring = new InMemorySourceScoring(resultWithWarnings());

        assertEquals("fast-crap: " + parameter + " has an empty entry",
                refused(reportRun().given(parameter, (String) null).settings(), sourceScoring).getMessage());
        assertEquals(List.of(), sourceScoring.requests());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"includes", "excludes", "classesDirectories", "execFiles"})
    void an_empty_entry_is_refused_in_a_class_execution(String parameter) {
        final PluginSettings settings = Execution.at(base).given(parameter, (String) null).settings();

        assertEquals("fast-crap: " + parameter + " has an empty entry",
                refused(settings, new InMemorySourceScoring(resultWithWarnings())).getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"classesDirectories", "execFiles"})
    void an_empty_class_entry_is_refused_when_asking_whether_there_are_classes_to_score(String parameter) {
        final PluginSettings settings = Execution.at(base).given(parameter, (String) null).settings();

        assertEquals("fast-crap: " + parameter + " has an empty entry",
                assertThrows(MojoExecutionException.class, () -> PluginRun.hasClassesToScore(settings)).getMessage());
    }

    @Test
    void the_report_files_name_the_reports_where_a_class_execution_names_its_classes() {
        assertEquals(List.of(base.resolve("coverage/a.json")), PluginRun.files(reportRun().settings())
                .classLocations());
        assertEquals(List.of(base.resolve("target/classes")), PluginRun.files(Execution.at(base).settings())
                .classLocations());
    }

    @Test
    void sources_without_reports_are_refused() {
        final PluginSettings settings = Execution.at(base).given("sources", "src").settings();

        assertEquals("fast-crap: sources goes with coverageReports",
                refused(settings, new InMemorySourceScoring(resultWithWarnings())).getMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("absentReports")
    void the_first_absent_report_is_refused_unless_every_report_is_absent_and_missing_coverage_is_skip(String label,
            String missingCoverage, List<String> reports, String firstAbsent) {
        final PluginSettings settings = Execution.at(base).given("coverageReports", reports.toArray(String[]::new))
                .missingCoverage(missingCoverage).settings();
        final InMemorySourceScoring sourceScoring = new InMemorySourceScoring(resultWithWarnings());

        assertEquals("fast-crap: coverage report " + firstAbsent + " does not exist",
                refused(settings, sourceScoring).getMessage());
        assertEquals(List.of(), sourceScoring.requests());
        assertEquals(List.of(), log.lines());
    }

    static Stream<Arguments> absentReports() {
        return Stream.of(
                Arguments.of("the only report, uncovered", "uncovered", List.of("coverage/b.json"),
                        "coverage/b.json"),
                Arguments.of("both of two, uncovered", "uncovered", List.of("coverage/b.json", "coverage/c.json"),
                        "coverage/b.json"),
                Arguments.of("the second of two, skip", "skip", List.of("coverage/a.json", "coverage/b.json"),
                        "coverage/b.json"),
                Arguments.of("the first of two, skip", "skip", List.of("coverage/b.json", "coverage/a.json"),
                        "coverage/b.json"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("everyReportAbsent")
    void every_report_absent_skips_the_execution_when_missing_coverage_is_skip(String label, List<String> reports,
            String shown) throws Exception {
        final PluginSettings settings = Execution.at(base).given("coverageReports", reports.toArray(String[]::new))
                .missingCoverage("skip").settings();
        final InMemorySourceScoring sourceScoring = new InMemorySourceScoring(resultWithWarnings());

        assertEquals(Optional.empty(), run(settings, sourceScoring));
        assertEquals(List.of("WARN fast-crap: no coverage report at " + shown + "; execution skipped"), log.lines());
        assertEquals(List.of(), sourceScoring.requests());
    }

    static Stream<Arguments> everyReportAbsent() {
        return Stream.of(
                Arguments.of("the only report", List.of("coverage/b.json"), "coverage/b.json"),
                Arguments.of("two reports", List.of("coverage/b.json", "coverage/c.json"),
                        "coverage/b.json, coverage/c.json"));
    }

    @Test
    void a_report_that_is_a_directory_is_not_missing_and_the_scoring_refuses_it() {
        final InMemorySourceScoring sourceScoring = new InMemorySourceScoring(new InvalidInput(
                "fast-crap: cannot read " + base.resolve("coverage") + " (Is a directory)"));

        assertEquals("fast-crap: cannot read coverage (Is a directory)", refused(
                Execution.at(base).given("coverageReports", "coverage").settings(), sourceScoring).getMessage());
        assertEquals(1, sourceScoring.requests().size());
    }

    @Test
    void publishing_writes_the_html_report_and_returns_the_console_lines() throws Exception {
        final PluginSettings settings = reportRun().settings();
        final Optional<ScoringResult> scored = run(settings, new InMemorySourceScoring(resultWithWarnings()));

        final List<String> lines = PluginRun.publish(settings,
                ReportsFactory.reports(PluginRun.version(), Clock.systemUTC()), scored.get(), RunMode.GATE, log);

        assertTrue(Files.exists(base.resolve("target/reports/fast-crap/index.html")));
        assertFalse(lines.isEmpty());
        assertEquals(lines.stream().map("INFO "::concat).toList(), log.lines());
    }

    @Test
    void a_class_execution_has_classes_to_score_only_when_the_module_holds_a_class_and_is_not_a_pom()
            throws Exception {
        final PluginSettings jar = Execution.at(base).packaging("jar").settings();
        assertFalse(PluginRun.hasClassesToScore(jar));

        Files.createDirectories(base.resolve("target/classes"));
        Files.writeString(base.resolve("target/classes/notes.txt"), "x");
        assertFalse(PluginRun.hasClassesToScore(jar));
        Files.writeString(base.resolve("target/classes/A.class"), "x");

        assertTrue(PluginRun.hasClassesToScore(jar));
        assertFalse(PluginRun.hasClassesToScore(Execution.at(base).packaging("pom").settings()));
    }
}
