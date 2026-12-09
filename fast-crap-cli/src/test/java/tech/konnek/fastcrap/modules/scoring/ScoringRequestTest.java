package tech.konnek.fastcrap.modules.scoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ScoringRequestTest {

    private static final ClassFilter NO_FILTER = new ClassFilter(List.of(), List.of());

    private static ScoringRequest requestWith(List<Path> classLocations, double threshold) {
        return new ScoringRequest(classLocations, List.of(), threshold, CoverageKind.INSTRUCTION, NO_FILTER);
    }

    @Test
    void empty_class_locations_are_refused() {
        assertThrows(IllegalArgumentException.class, () -> requestWith(List.of(), 30.0));
    }

    @ParameterizedTest(name = "threshold {0} is refused")
    @ValueSource(doubles = {0.0, -1.0, Double.NaN})
    void a_threshold_that_is_not_above_zero_is_refused(double threshold) {
        assertThrows(IllegalArgumentException.class, () -> requestWith(List.of(Path.of("classes")), threshold));
    }

    @Test
    void the_smallest_positive_threshold_is_accepted() {
        assertDoesNotThrow(() -> requestWith(List.of(Path.of("classes")), Double.MIN_VALUE));
    }

    @Test
    void the_request_keeps_its_own_copy_of_the_paths() {
        final List<Path> classLocations = new ArrayList<>(List.of(Path.of("classes")));
        final List<Path> execFiles = new ArrayList<>(List.of(Path.of("jacoco.exec")));
        final ScoringRequest request =
                new ScoringRequest(classLocations, execFiles, 30.0, CoverageKind.INSTRUCTION, NO_FILTER);

        classLocations.clear();
        execFiles.clear();

        assertEquals(List.of(Path.of("classes")), request.classLocations());
        assertEquals(List.of(Path.of("jacoco.exec")), request.execFiles());
    }
}
