package tech.konnek.fastcrap.modules.scoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class SourceScoringRequestTest {

    private static final ClassFilter NO_FILTER = new ClassFilter(List.of(), List.of());

    private static final Path BASE = Path.of("").toAbsolutePath();

    private static SourceScoringRequest requestWith(List<Path> coverageReports, double threshold) {
        return new SourceScoringRequest(coverageReports, List.of(), threshold, CoverageKind.INSTRUCTION, NO_FILTER,
                BASE);
    }

    @Test
    void an_empty_report_list_is_refused() {
        assertThrows(IllegalArgumentException.class, () -> requestWith(List.of(), 30.0));
    }

    @ParameterizedTest(name = "threshold {0} is refused")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN})
    void a_threshold_that_is_not_above_zero_is_refused(double threshold) {
        assertThrows(IllegalArgumentException.class, () -> requestWith(List.of(Path.of("clover.xml")), threshold));
    }

    @Test
    void the_smallest_positive_threshold_is_accepted() {
        assertDoesNotThrow(() -> requestWith(List.of(Path.of("clover.xml")), Double.MIN_VALUE));
    }

    @Test
    void the_base_directory_is_made_absolute_and_normalized() {
        final SourceScoringRequest request = new SourceScoringRequest(List.of(Path.of("clover.xml")), List.of(), 30.0,
                CoverageKind.INSTRUCTION, NO_FILTER, Path.of("a/../b"));

        assertEquals(Path.of("b").toAbsolutePath(), request.base());
    }

    @Test
    void the_request_keeps_its_own_copy_of_the_lists() {
        final List<Path> reports = new ArrayList<>(List.of(Path.of("clover.xml")));
        final List<Path> roots = new ArrayList<>(List.of(Path.of("src")));
        final SourceScoringRequest request =
                new SourceScoringRequest(reports, roots, 30.0, CoverageKind.INSTRUCTION, NO_FILTER, BASE);

        reports.clear();
        roots.clear();

        assertEquals(List.of(Path.of("clover.xml")), request.coverageReports());
        assertEquals(List.of(Path.of("src")), request.sourceRoots());
    }
}
