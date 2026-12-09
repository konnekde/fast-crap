package tech.konnek.fastcrap.modules.scoring;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ScoringResultTest {

    @Test
    void the_result_keeps_its_own_copy_of_the_scores() {
        final List<MethodScore> scores = new ArrayList<>(List.of(
                new MethodScore(new MethodId("com.example.X", "m", "()V", "com.example.X#m()"), 1, 1.0, 1.0, 0.0,
                        false)));
        final ScoringResult result = new ScoringResult(scores,
                new Summary(1, 0, 1.0, 0.0, 0.0, 30.0, CoverageKind.INSTRUCTION));

        scores.clear();

        assertEquals(1, result.scores().size());
    }
}
