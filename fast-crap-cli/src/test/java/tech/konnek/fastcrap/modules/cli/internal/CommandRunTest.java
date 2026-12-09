package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.Jars;
import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.ReportNotWritten;
import tech.konnek.fastcrap.modules.reports.ReportsFactory;
import tech.konnek.fastcrap.modules.scoring.ClassFilter;
import tech.konnek.fastcrap.modules.scoring.CoverageKind;
import tech.konnek.fastcrap.modules.scoring.InvalidInput;
import tech.konnek.fastcrap.modules.scoring.ScoringFactory;
import tech.konnek.fastcrap.modules.scoring.ScoringRequest;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
                ReportsFactory.reports("dev", Clock.systemUTC()));
    }

    private final InMemoryReports reports = new InMemoryReports(List.of("line one", "line two"));

    private int run(InMemoryCrapScoring scoring, String... args) {
        return CommandRun.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8), scoring, reports);
    }

    private static ScoringResult resultWithMethodsAboveTheThreshold(int above) {
        return new ScoringResult(List.of(), new Summary(10, above, 0.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION));
    }

    @Test
    void nothing_above_the_threshold_exits_zero_and_prints_the_console_lines() {
        final int exit = run(resultWithMethodsAboveTheThreshold(0), ARGS);

        assertEquals(0, exit);
        assertEquals("line one%nline two%n".formatted(), out.toString(StandardCharsets.UTF_8));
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
    void the_coverage_kind_is_read_ignoring_case_under_the_turkish_locale() {
        final Locale before = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr"));
        try {
            assertEquals(List.of(CoverageKind.LINE), coverageKindsRequestedWith("--coverage", "line"));
        } finally {
            Locale.setDefault(before);
        }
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
                new InMemoryCrapScoring(resultWithMethodsAboveTheThreshold(0)), failing);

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
    void a_method_above_the_threshold_exits_one_and_prints_the_console_lines() {
        final int exit = run(resultWithMethodsAboveTheThreshold(1), ARGS);

        assertEquals(1, exit);
        assertEquals("line one%nline two%n".formatted(), out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void an_input_error_prints_its_message_on_the_error_stream_and_exits_two() {
        final int exit = run(new InMemoryCrapScoring(() -> {
            throw new InvalidInput("fast-crap: no class files at build/clases");
        }), ARGS);

        assertEquals(2, exit);
        assertEquals("fast-crap: no class files at build/clases%n".formatted(), err.toString(StandardCharsets.UTF_8));
        assertEquals("", out.toString(StandardCharsets.UTF_8));
    }

    @Test
    void an_unexpected_exception_is_reported_as_an_internal_error_and_exits_two() {
        final int exit = run(new InMemoryCrapScoring(() -> {
            throw new IllegalStateException("boom");
        }), ARGS);

        assertEquals(2, exit);
        assertEquals("fast-crap: internal error: java.lang.IllegalStateException: boom%n".formatted(),
                err.toString(StandardCharsets.UTF_8));
        assertEquals("", out.toString(StandardCharsets.UTF_8));
    }

    private static final String USAGE = """
            Usage: fast-crap --classes <dir or jar> --exec <file> --threshold <number>
              --classes <dir or jar>  compiled classes to score; repeatable
              --exec <file>           JaCoCo coverage file; repeatable, merged
              --threshold <number>    CRAP score above which a method fails; required, above 0
              --html <file>           HTML report path; default target/reports/fast-crap/index.html
              --json <file>           JSON report path; not written unless named
              --xml <file>            crap4j XML report path; not written unless named
              --include <glob>        score only classes matching the glob; repeatable
              --exclude <glob>        leave classes matching the glob out; repeatable, wins over --include
              --coverage <kind>       instruction, line or branch; default instruction
              --help                  print this text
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
    void arguments_that_cannot_be_used_print_the_usage_and_exit_two(String label, String message, String[] args) {
        final int exit = run(resultWithMethodsAboveTheThreshold(0), args);

        assertEquals(2, exit);
        assertEquals(message + USAGE, text(err));
        assertEquals("", text(out));
    }

    static Stream<Arguments> argumentsThatNeedUsage() {
        return Stream.of(
                Arguments.of("an unknown flag", "", new String[] {"--bogus"}),
                Arguments.of("--classes missing", "", new String[] {"--exec", "e", "--threshold", "30"}),
                Arguments.of("--exec missing", "", new String[] {"--classes", "c", "--threshold", "30"}),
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
