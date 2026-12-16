package tech.konnek.fastcrap.modules.scoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static tech.konnek.fastcrap.modules.scoring.PhpProject.stmt;

class WindowsReportNamesTest {

    private static final String SHOWN = "%s/reports/clover.xml";

    private static Path spelledWithBackslash(Path dir) {
        return dir.resolve("reports\\clover.xml");
    }

    private static Path copiedToBackslashName(Path dir, Path report) throws IOException {
        return Files.copy(report, spelledWithBackslash(dir));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void a_refusal_names_the_report_with_slashes(String label, String content, String message, @TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.at(dir);
        final Path report = copiedToBackslashName(dir, project.writeReport(content));

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals(message.formatted(SHOWN.formatted(dir)), refusal.getMessage());
    }

    static Stream<Arguments> a_refusal_names_the_report_with_slashes() {
        return Stream.of(
                arguments("an empty report", "", "fast-crap: %s is empty; run the tests again"),
                arguments("a report in an unknown format", "{\"a\":1}",
                        "fast-crap: %s is not a Clover XML, Cobertura XML or Istanbul JSON coverage report"));
    }

    @Test
    void a_report_that_cannot_be_read_is_named_with_slashes(@TempDir Path dir) {
        final Path report = spelledWithBackslash(dir);

        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> PhpProject.at(dir).scoreReports(30.0, report));

        assertEquals("fast-crap: cannot read %s (%s)".formatted(SHOWN.formatted(dir), report),
                refusal.getMessage());
    }

    @Test
    void a_report_without_functions_is_named_with_slashes_in_the_refusal_and_its_warning(@TempDir Path dir)
            throws Exception {
        final PhpProject project = PhpProject.at(dir);
        final Path report = copiedToBackslashName(dir,
                project.writeCoberturaReport("<coverage><sources/><packages/></coverage>"));

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals("fast-crap: no functions to score in " + SHOWN.formatted(dir), refusal.getMessage());
        assertEquals(List.of(("fast-crap: %s is a Cobertura report, which has no statements; its files are scored by "
                + "line coverage").formatted(SHOWN.formatted(dir))), refusal.warnings());
    }

    @Test
    void a_report_without_branch_coverage_is_named_with_slashes_in_its_warning(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).file("src/A.php", PhpProject.THIN_SOURCE)
                .clover(PhpProject.THIN_CLOVER.toArray(String[]::new)).coverage(CoverageKind.BRANCH);
        final Path report = copiedToBackslashName(dir, project.writeReport());

        final ScoringResult result = project.scoreReports(30.0, report);

        assertEquals(List.of("fast-crap: %s has no branch coverage; its functions score 100%% if called, else 0%%"
                .formatted(SHOWN.formatted(dir))), result.warnings());
    }

    @Test
    void a_report_naming_a_missing_source_is_named_with_slashes(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).cloverNamed("/does-not-exist/app/src/A.php", stmt(4, 1));
        final Path report = copiedToBackslashName(dir, project.writeReport());

        final InvalidInput refusal = assertThrows(InvalidInput.class, () -> project.scoreReports(30.0, report));

        assertEquals(("fast-crap: %s names /does-not-exist/app/src/A.php, which does not exist; give --sources <dir> "
                + "when the tests ran elsewhere").formatted(SHOWN.formatted(dir)), refusal.getMessage());
    }

    @Test
    void a_sources_root_is_named_with_slashes(@TempDir Path dir) throws Exception {
        final PhpProject project = PhpProject.at(dir).cloverNamed("/does-not-exist/app/src/A.php", stmt(4, 1));
        final Path report = project.writeReport();

        final InvalidInput refusal = assertThrows(InvalidInput.class,
                () -> project.scoreReportsFrom(List.of(dir.resolve("gone\\src")), 30.0, report));

        assertEquals(("fast-crap: %s names /does-not-exist/app/src/A.php, which does not exist here or under "
                + "--sources %s/gone/src").formatted(report, dir), refusal.getMessage());
    }
}
