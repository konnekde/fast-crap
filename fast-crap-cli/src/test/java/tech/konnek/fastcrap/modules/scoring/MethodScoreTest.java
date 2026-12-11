package tech.konnek.fastcrap.modules.scoring;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MethodScoreTest {

    private static MethodScore scoreWithCoverage(double coverage) {
        return new MethodScore(new MethodId("com.example.Order", "price", "()V", "com.example.Order#price()", ""), 1,
                coverage, 1.0, 0.0, false);
    }

    @ParameterizedTest(name = "coverage {0} is refused")
    @ValueSource(doubles = {-0.01, 1.01})
    void a_coverage_outside_zero_to_one_is_refused(double coverage) {
        assertThrows(IllegalArgumentException.class, () -> scoreWithCoverage(coverage));
    }

    @ParameterizedTest(name = "coverage {0} is accepted")
    @ValueSource(doubles = {0.0, 1.0})
    void the_coverage_bounds_are_accepted(double coverage) {
        assertDoesNotThrow(() -> scoreWithCoverage(coverage));
    }
}
