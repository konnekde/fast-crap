package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.Jars;
import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InvalidInputTest {

    private static final ClassFilter NO_FILTER = new ClassFilter(List.of(), List.of());

    @TempDir
    Path dir;

    private String refusalMessage(List<Path> classLocations, List<Path> execFiles) {
        return refusalMessage(classLocations, execFiles, NO_FILTER);
    }

    private String refusalMessage(List<Path> classLocations, List<Path> execFiles, ClassFilter filter) {
        return refusalMessage(classLocations, execFiles, filter, CoverageKind.INSTRUCTION);
    }

    private String refusalMessage(List<Path> classLocations, List<Path> execFiles, ClassFilter filter,
                                  CoverageKind kind) {
        return assertThrows(InvalidInput.class, () -> ScoringFactory.scoring().score(
                new ScoringRequest(classLocations, execFiles, 30.0, kind, filter))).getMessage();
    }

    @Test
    void a_class_path_that_does_not_exist_is_refused() {
        final Path missing = dir.resolve("build/clases");

        assertEquals("fast-crap: no class files at " + missing, refusalMessage(List.of(missing), List.of()));
    }

    private Path classes;

    @BeforeEach
    void compileTiny() throws Exception {
        classes = FixtureBuild.compile(dir.resolve("build"), "fixtures/Tiny.java").classes();
    }

    private Path execWith(byte[] bytes) throws IOException {
        return Files.write(dir.resolve("target-jacoco.exec"), bytes);
    }

    @Test
    void an_exec_file_that_does_not_exist_is_refused() {
        final Path missing = dir.resolve("target/jacoco.exec");

        assertEquals("fast-crap: no coverage file at " + missing, refusalMessage(List.of(classes), List.of(missing)));
    }

    @Test
    void a_text_file_as_exec_is_refused() throws Exception {
        final Path exec = execWith("not coverage".getBytes(StandardCharsets.UTF_8));

        assertEquals("fast-crap: " + exec + " is not a JaCoCo coverage file this release reads "
                + "(Invalid execution data file.)",
                refusalMessage(List.of(classes), List.of(exec)));
    }

    @Test
    void an_exec_file_of_an_older_jacoco_format_is_refused() throws Exception {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        final DataOutputStream out = new DataOutputStream(bytes);
        out.writeByte(0x01);
        out.writeChar(0xC0C0);
        out.writeChar(0x1006);
        final Path exec = execWith(bytes.toByteArray());

        assertEquals("fast-crap: " + exec + " is not a JaCoCo coverage file this release reads "
                + "(Cannot read execution data version 0x1006. "
                + "This version of JaCoCo uses execution data version 0x1007.)",
                refusalMessage(List.of(classes), List.of(exec)));
    }

    @Test
    void an_empty_exec_file_is_refused() throws Exception {
        final Path exec = execWith(new byte[0]);

        assertEquals("fast-crap: " + exec + " is empty; run the tests again, then fast-crap",
                refusalMessage(List.of(classes), List.of(exec)));
    }

    private static final List<String> STALENESS = List.of("Alpha", "Bravo", "Charlie", "Delta", "Echo");

    private static String[] stalenessSources(int fromSecondBuild) {
        return IntStream.range(0, STALENESS.size())
                .mapToObj(index -> "staleness/v" + (index < fromSecondBuild ? 2 : 1) + "/" + STALENESS.get(index)
                        + ".java").toArray(String[]::new);
    }

    private Path recordedAgainstFirstBuild() throws Exception {
        final FixtureBuild first = FixtureBuild.compile(dir.resolve("first"), stalenessSources(0));
        for (final String name : STALENESS) {
            first.run("com.example." + name, "go");
        }
        return first.exec();
    }

    @ParameterizedTest(name = "{0} stale")
    @CsvSource(delimiter = '|', value = {
        "1|''", "2|' (and 1 more class)'", "5|' (and 4 more classes)'"})
    void classes_built_after_the_coverage_was_recorded_are_refused(int stale, String more) throws Exception {
        final Path exec = recordedAgainstFirstBuild();
        final Path current = FixtureBuild.compile(dir.resolve("current"), stalenessSources(stale)).classes();

        assertEquals("fast-crap: " + exec + " was recorded against a different build of com.example.Alpha"
                + more + "; run the tests again, then fast-crap",
                refusalMessage(List.of(current), List.of(exec)));
    }

    private Path recordedAgainst(String folder, String name, int build) throws Exception {
        return FixtureBuild.compile(dir.resolve(folder), "staleness/v" + build + "/" + name + ".java")
                .run("com.example." + name, "go").exec();
    }

    @Test
    void every_exec_file_is_named_when_several_were_recorded_against_other_builds() throws Exception {
        final Path alphaExec = recordedAgainst("alpha-first", "Alpha", 1);
        final Path bravoExec = recordedAgainst("bravo-first", "Bravo", 1);
        final Path bravoNow = FixtureBuild.compile(dir.resolve("bravo-now"), "staleness/v2/Bravo.java").classes();
        final Path alphaNow = FixtureBuild.compile(dir.resolve("alpha-now"), "staleness/v2/Alpha.java").classes();

        assertEquals("fast-crap: " + alphaExec + ", " + bravoExec + " were recorded against a different build of "
                + "com.example.Alpha (and 1 more class); run the tests again, then fast-crap",
                refusalMessage(List.of(bravoNow, alphaNow), List.of(alphaExec, bravoExec)));
    }

    @Test
    void an_exec_file_appended_across_two_builds_of_a_class_scores_the_current_build() throws Exception {
        final Path exec = recordedAgainst("old", "Alpha", 1);
        final FixtureBuild current = FixtureBuild.compile(dir.resolve("current"), "staleness/v2/Alpha.java")
                .run("com.example.Alpha", "go");
        Files.write(exec, Files.readAllBytes(current.exec()), StandardOpenOption.APPEND);

        final ScoringResult result = assertDoesNotThrow(() -> ScoringFactory.scoring().score(
                new ScoringRequest(List.of(current.classes()), List.of(exec), 30.0, CoverageKind.INSTRUCTION,
                        NO_FILTER)));

        assertEquals(1.0, ScoreRows.row(result, "com.example.Alpha#go()").coverage());
    }

    @Test
    void coverage_recorded_against_an_older_build_in_a_second_lane_is_ignored() throws Exception {
        final Path older = recordedAgainst("old", "Alpha", 1);
        final FixtureBuild current = FixtureBuild.compile(dir.resolve("current"), "staleness/v2/Alpha.java")
                .run("com.example.Alpha", "go");
        final Path newer = current.exec();

        final ScoringResult result = assertDoesNotThrow(() -> FixtureBuild.scoreTogether(
                List.of(current.classes()), List.of(older, newer), 30.0));

        assertEquals(1.0, ScoreRows.row(result, "com.example.Alpha#go()").coverage());
    }

    @Test
    void a_class_in_two_class_locations_is_refused() throws Exception {
        final Path built = FixtureBuild.compile(dir.resolve("built"), "fixtures/Tiny.java").classes();
        final Path jar = Jars.pack(dir.resolve("lib/tiny.jar"), built);

        assertEquals("fast-crap: com.example.Tiny is in both " + built + " and " + jar + "; give each class once",
                refusalMessage(List.of(built, jar), List.of()));
    }

    @Test
    void the_class_named_when_several_are_in_two_class_locations_is_the_first_in_class_name_order()
            throws Exception {
        final Path built = FixtureBuild.compile(dir.resolve("built"), "fixtures/Signatures.java", "fixtures/Cart.java")
                .classes();
        final Path copies = Files.createDirectories(dir.resolve("copies"));
        for (final String name : List.of("Signatures.class", "Signatures$Line.class")) {
            Files.copy(built.resolve("com/example").resolve(name), copies.resolve(name));
        }

        assertEquals("fast-crap: com.example.Signatures is in both " + built + " and " + copies
                + "; give each class once", refusalMessage(List.of(built, copies), List.of()));
    }

    @ParameterizedTest(name = "--release {0}")
    @CsvSource({"17, 61", "20, 64"})
    void a_class_compiled_for_a_release_before_21_is_refused(int release, int classVersion) throws Exception {
        final Path old = FixtureBuild.compile(dir.resolve("old"), release, "fixtures/Tiny.java").classes();

        assertEquals("fast-crap: com/example/Tiny.class is compiled for Java " + release + " (class version "
                + classVersion + "); fast-crap scores Java 21 and newer", refusalMessage(List.of(old), List.of()));
    }

    @Test
    void a_class_with_a_version_newer_than_the_bytecode_library_reads_is_refused() throws Exception {
        final Path file = classes.resolve("com/example/Tiny.class");
        final byte[] bytes = Files.readAllBytes(file);
        bytes[6] = 0;
        bytes[7] = 72;
        Files.write(file, bytes);

        assertEquals("fast-crap: com/example/Tiny.class has class version 72, newer than this fast-crap release "
                + "reads; update fast-crap", refusalMessage(List.of(classes), List.of()));
    }

    @Test
    void a_class_compiled_for_an_old_release_is_refused_before_the_coverage_file_is_read() throws Exception {
        final Path old = FixtureBuild.compile(dir.resolve("old"), 17, "fixtures/Tiny.java").classes();

        assertEquals("fast-crap: com/example/Tiny.class is compiled for Java 17 (class version 61); fast-crap "
                + "scores Java 21 and newer", refusalMessage(List.of(old), List.of(dir.resolve("missing.exec"))));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "a zero-byte class file||the file is empty",
        "a garbage class file|not a class file|it does not start with the class file magic number"})
    void a_class_file_that_cannot_be_read_is_refused(String label, String content, String reason) throws Exception {
        final Path broken = Files.write(Files.createDirectories(dir.resolve("broken")).resolve("Broken.class"),
                content == null ? new byte[0] : content.getBytes(StandardCharsets.UTF_8));

        assertEquals("fast-crap: " + broken + " is not a readable class file (" + reason + ")",
                refusalMessage(List.of(broken.getParent()), List.of()));
    }

    @Test
    void a_class_file_cut_short_is_refused() throws Exception {
        final Path file = classes.resolve("com/example/Tiny.class");
        Files.write(file, Arrays.copyOf(Files.readAllBytes(file), 100));

        assertEquals("fast-crap: " + file + " is not a readable class file (it is truncated or corrupt)",
                refusalMessage(List.of(classes), List.of()));
    }

    @Test
    void a_jar_entry_larger_than_64_mib_is_refused() throws Exception {
        final Path jar = dir.resolve("lib/bomb.jar");
        Files.createDirectories(jar.getParent());
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new JarEntry("com/example/Big.class"));
            final byte[] zeros = new byte[1 << 20];
            for (int mib = 0; mib < 64; mib++) {
                out.write(zeros);
            }
            out.write(0);
            out.closeEntry();
        }

        assertEquals("fast-crap: " + jar + "!/com/example/Big.class is not a readable class file "
                + "(it is larger than 64 MiB)", refusalMessage(List.of(jar), List.of()));
    }

    @Test
    void an_empty_class_directory_has_no_methods_to_score() throws Exception {
        final Path empty = Files.createDirectories(dir.resolve("target/classes"));

        assertEquals("fast-crap: no methods to score in " + empty, refusalMessage(List.of(empty), List.of()));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "only interfaces|fixtures/Marker.java",
        "only generated classes|fixtures/Generated.java,fixtures/GeneratedByTool.java"})
    void classes_without_scorable_methods_have_no_methods_to_score(String label, String sources) throws Exception {
        final Path built = FixtureBuild.compile(dir.resolve("none"), sources.split(",")).classes();

        assertEquals("fast-crap: no methods to score in " + built, refusalMessage(List.of(built), List.of()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("filtersThatLeaveNothing")
    void a_filter_that_leaves_no_class_has_no_methods_to_score(String label, ClassFilter filter) {
        assertEquals("fast-crap: no methods to score in " + classes,
                refusalMessage(List.of(classes), List.of(), filter));
    }

    static Stream<Arguments> filtersThatLeaveNothing() {
        return Stream.of(
                Arguments.of("everything excluded", new ClassFilter(List.of(), List.of("**"))),
                Arguments.of("an include that matches nothing", new ClassFilter(List.of("org.nowhere.**"), List.of())));
    }

    @Test
    void line_coverage_of_a_class_compiled_without_line_numbers_is_refused() throws Exception {
        final Path built = FixtureBuild.compileWithoutLineNumbers(dir.resolve("no-lines"), "fixtures/Tiny.java")
                .classes();

        assertEquals("fast-crap: com/example/Tiny.class was compiled without line numbers; "
                + "use --coverage instruction or compile with -g",
                refusalMessage(List.of(built), List.of(), NO_FILTER, CoverageKind.LINE));
    }

    @Test
    void the_class_named_when_several_have_no_line_numbers_is_the_first_in_class_name_order() throws Exception {
        final Path bravo = FixtureBuild.compileWithoutLineNumbers(dir.resolve("bravo"), "staleness/v1/Bravo.java")
                .classes();
        final Path alpha = FixtureBuild.compileWithoutLineNumbers(dir.resolve("alpha"), "staleness/v1/Alpha.java")
                .classes();

        assertEquals("fast-crap: com/example/Alpha.class was compiled without line numbers; "
                + "use --coverage instruction or compile with -g",
                refusalMessage(List.of(bravo, alpha), List.of(), NO_FILTER, CoverageKind.LINE));
    }

    @Test
    void instruction_coverage_of_a_class_compiled_without_line_numbers_is_scored() throws Exception {
        final FixtureBuild build = FixtureBuild.compileWithoutLineNumbers(dir.resolve("no-lines"),
                "fixtures/Tiny.java");

        assertEquals(3, build.scoreWithoutCoverage(30.0).summary().methods());
    }

    @Test
    void every_class_location_is_named_when_none_has_methods_to_score() throws Exception {
        final Path first = Files.createDirectories(dir.resolve("first-classes"));
        final Path second = Files.createDirectories(dir.resolve("second-classes"));

        assertEquals("fast-crap: no methods to score in " + first + ", " + second,
                refusalMessage(List.of(first, second), List.of()));
    }
}
