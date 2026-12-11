package tech.konnek.fastcrap.modules.scoring;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoringResultTest {

    private static final Summary SUMMARY = new Summary(1, 0, 1.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION);

    @Test
    void the_result_keeps_its_own_copy_of_the_scores() {
        final List<MethodScore> scores = new ArrayList<>(List.of(
                new MethodScore(new MethodId("com.example.X", "m", "()V", "com.example.X#m()", ""), 1, 1.0, 1.0, 0.0,
                        false)));
        final ScoringResult result = new ScoringResult(scores, SUMMARY, List.of());

        scores.clear();

        assertEquals(1, result.scores().size());
    }

    @Test
    void the_result_keeps_its_own_copy_of_the_warnings() {
        final List<String> warnings = new ArrayList<>(List.of("fast-crap: a warning"));
        final ScoringResult result = new ScoringResult(List.of(), SUMMARY, warnings);

        warnings.clear();

        assertEquals(List.of("fast-crap: a warning"), result.warnings());
    }
}
