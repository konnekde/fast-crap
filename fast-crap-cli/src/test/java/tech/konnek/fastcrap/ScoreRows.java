package tech.konnek.fastcrap;

import tech.konnek.fastcrap.modules.scoring.MethodScore;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

public final class ScoreRows {

    private ScoreRows() {
    }

    public static MethodScore row(ScoringResult result, String displayName) {
        return result.scores().stream()
                .filter(score -> score.id().displayName().equals(displayName))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no row for " + displayName + " in " + result.scores()));
    }
}
