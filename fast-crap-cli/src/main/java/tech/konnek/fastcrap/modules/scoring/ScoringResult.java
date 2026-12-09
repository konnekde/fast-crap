package tech.konnek.fastcrap.modules.scoring;

import java.util.List;

public record ScoringResult(List<MethodScore> scores, Summary summary) {

    public ScoringResult {
        scores = List.copyOf(scores);
    }
}
