package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.CoverageKind;
import tech.konnek.fastcrap.modules.scoring.MethodScore;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import java.util.Comparator;
import java.util.List;

final class Ranking {

    private static final double PERCENT = 100.0;

    private Ranking() {
    }

    static ScoringResult result(List<MethodScore> scores, double threshold, CoverageKind coverage,
                                List<String> warnings) {
        final List<MethodScore> ranked = scores.stream()
                .sorted(Comparator.comparingDouble(MethodScore::crap).reversed()
                        .thenComparing(score -> score.id().displayName()))
                .toList();
        return new ScoringResult(ranked, summary(ranked, threshold, coverage), warnings);
    }

    private static Summary summary(List<MethodScore> scores, double threshold, CoverageKind coverage) {
        final int above = (int) scores.stream().filter(MethodScore::aboveThreshold).count();
        return new Summary(scores.size(), above, highest(scores),
                scores.stream().mapToDouble(MethodScore::crapLoad).sum(), PERCENT * above / scores.size(),
                threshold, coverage);
    }

    private static double highest(List<MethodScore> scores) {
        return scores.stream().mapToDouble(MethodScore::crap).max().orElse(0);
    }
}
