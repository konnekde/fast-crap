package tech.konnek.fastcrap.modules.scoring;

import java.util.List;

public record ScoringResult(List<MethodScore> scores, Summary summary, List<String> warnings) {

    public ScoringResult {
        scores = List.copyOf(scores);
        warnings = List.copyOf(warnings);
    }
}
