package tech.konnek.fastcrap.modules.scoring;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.nio.file.*;
import java.util.*;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static tech.konnek.fastcrap.modules.scoring.CoberturaXml.*;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.*;
import static tech.konnek.fastcrap.modules.scoring.SourceScoringSupport.*;

/** Files the filter leaves out are not scored, parsed or read, and a run left with nothing says so. */
class SourceScoringFiltersTest {

    private static final String GO_SOURCE = "<?php\nnamespace App;\nclass B {\n    function go() { return 1; }\n}\n";

    @Test
    void an_excluded_file_gives_no_row(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).file("src/B.php", GO_SOURCE)
                .clover(method(4, "go", 1), stmt(4, 1));

        final ScoringResult result = project.scoreReportsFiltered(excluding(dir + "/src/B.php"), 30.0,
                project.writeReport());

        assertEquals(List.of("App\\A::run"), names(result));
    }

    @Test
    void an_excluded_file_is_not_parsed(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new))
                .file("src/Broken.php", "<?php\n$abcd = ;\n").clover(stmt(2, 0));

        final ScoringResult result = project.scoreReportsFiltered(excluding(dir + "/src/Broken.php"), 30.0,
                project.writeReport());

        assertEquals(List.of("App\\A::run"), names(result));
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void an_excluded_file_is_not_read(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).file("src/B.php", GO_SOURCE)
                .clover(method(4, "go", 1), stmt(4, 1));
        final Path unreadable = dir.resolve("src/B.php");
        Files.setPosixFilePermissions(unreadable, Set.of());
        assumeFalse(Files.isReadable(unreadable));

        final ScoringResult result = project.scoreReportsFiltered(excluding(dir + "/src/B.php"), 30.0,
                project.writeReport());

        assertEquals(List.of("App\\A::run"), names(result));
    }

    @Test
    void an_excluded_file_that_exists_nowhere_gives_no_error(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new))
                .cloverNamed(NAMED + "/src/gen/A.php", stmt(4, 1));

        final ScoringResult result = project.scoreReportsFiltered(excluding("**/gen/**"), 30.0,
                project.writeReport());

        assertEquals(List.of("App\\A::run"), names(result));
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void a_file_that_exists_nowhere_is_matched_on_the_path_the_report_names(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new))
                .cloverNamed(NAMED + "/src/gen/A.php", stmt(4, 1));
        final Path report = project.writeReport();

        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> project.scoreReportsFiltered(excluding("src/gen/**"), 30.0, report));

        assertEquals("fast-crap: " + report + " names " + NAMED + "/src/gen/A.php, which does not exist; give "
                + "--sources <dir> when the tests ran elsewhere", refusal.getMessage());
    }

    @Test
    void an_excluded_file_of_another_extension_is_not_skipped_with_a_warning(@TempDir Path dir) throws Exception {
        final String svelte = dir.toAbsolutePath() + "/src/App.svelte";
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).cloverNamed(svelte, stmt(1, 1));
        final Path report = project.writeReport();

        assertEquals(List.of(), project.scoreReportsFiltered(excluding("**/*.svelte"), 30.0, report).warnings());
        assertEquals(List.of(skipped(svelte)), project.scoreReportsFiltered(excluding(), 30.0, report).warnings());
    }

    @Test
    void a_cobertura_report_is_filtered_on_the_joined_path(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .file("src/B.php", GO_SOURCE)
                .cobertura(coberturaClass("src/A.php", coberturaMethod("run", hit(4, 1)), hit(4, 1)),
                        coberturaClass("src/B.php", coberturaMethod("go", hit(4, 1)), hit(4, 1)));
        final Path report = project.writeCobertura();

        final ScoringResult result = project.scoreReportsFiltered(excluding(dir + "/src/B.php"), 30.0, report);

        assertEquals(List.of("App\\A::run"), names(result));
        assertEquals(List.of(lineCoverageWarning(report)), result.warnings());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("everythingLeftOut")
    void everything_left_out_is_the_no_functions_error_with_the_warnings_so_far(String label, String first,
            String second, ClassFilter filter, @TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", first).clover(stmt(1, 1))
                .file("src/B.php", second).clover(stmt(1, 1))
                .cobertura(coberturaClass("src/A.php", "", hit(1, 1)), coberturaClass("src/B.php", "", hit(1, 1)));
        final Path clover = project.writeReport();
        final Path cobertura = project.writeCobertura();

        final InvalidInput fromClover = assertThrows(InvalidInput.class,
                () -> project.scoreReportsFiltered(filter, 30.0, clover));
        final InvalidInput fromCobertura = assertThrows(InvalidInput.class,
                () -> project.scoreReportsFiltered(filter, 30.0, cobertura));

        assertEquals("fast-crap: no functions to score in " + clover, fromClover.getMessage());
        assertEquals(List.of(), fromClover.warnings());
        assertEquals("fast-crap: no functions to score in " + cobertura, fromCobertura.getMessage());
        assertEquals(List.of(lineCoverageWarning(cobertura)), fromCobertura.warnings());
    }

    static Stream<Arguments> everythingLeftOut() {
        final String generated = PhpProject.THIN_SOURCE.replace("<?php\n", "<?php\n/** @generated */\n");
        final String generatedSibling = GO_SOURCE.replace("<?php\n", "<?php\n/** @generated */\n");
        return Stream.of(
                Arguments.of("every file excluded", PhpProject.THIN_SOURCE, GO_SOURCE, excluding("**/src/**")),
                Arguments.of("an include that matches nothing", PhpProject.THIN_SOURCE, GO_SOURCE,
                        new ClassFilter(List.of("**/nothing/**"), List.of())),
                Arguments.of("every file generated", generated, generatedSibling, excluding()),
                Arguments.of("one file excluded and one generated", generated, GO_SOURCE, excluding("**/B.php")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("filtersOnTheRelativePath")
    void a_row_is_named_and_filtered_relative_to_the_base_directory(String label, List<String> includes,
            @TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).base(dir)
                .file("src/A.php", "<?php\n$f = function () { return 1; };\n").clover();

        final ScoringResult result = project.scoreReportsFiltered(new ClassFilter(includes, List.of()), 30.0,
                project.writeReport());

        assertEquals(List.of("src/A.php$closure@2"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
    }

    static Stream<Arguments> filtersOnTheRelativePath() {
        return Stream.of(
                Arguments.of("no filter", List.of()),
                Arguments.of("a glob on the path relative to the base", List.of("src/**")));
    }
}
