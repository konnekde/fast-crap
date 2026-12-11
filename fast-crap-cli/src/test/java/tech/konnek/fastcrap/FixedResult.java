package tech.konnek.fastcrap;

import tech.konnek.fastcrap.modules.scoring.CoverageKind;
import tech.konnek.fastcrap.modules.scoring.MethodId;
import tech.konnek.fastcrap.modules.scoring.MethodScore;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import java.util.List;

/** The Phase 1 mock-up as a result, with unrounded values; one below-threshold row is a constructor. */
public final class FixedResult {

    public static final ScoringResult MOCK_UP = new ScoringResult(List.of(
            score("com.example.Order#price(Cart, int)", 12, 0.0, 156.04, true),
            score("com.example.Order#lambda$price$0(Item)", 8, 0.2142857, 39.0768, true),
            score("com.example.Invoice#total()", 6, 0.1, 32.2, true),
            score("com.example.Invoice#id()", 2, 1.0, 2.0, false),
            score("com.example.Order#<init>(Cart)", 1, 1.0, 1.0, false)),
            new Summary(412, 3, 156.04, 24.55, 0.7281553, 30.0, CoverageKind.INSTRUCTION), List.of());

    private FixedResult() {
    }

    public static ScoringResult withCoverage(CoverageKind kind) {
        final Summary summary = MOCK_UP.summary();
        return new ScoringResult(MOCK_UP.scores(), new Summary(summary.methods(), summary.aboveThreshold(),
                summary.highest(), summary.crapLoad(), summary.percentAboveThreshold(), summary.threshold(), kind),
                List.of());
    }

    public static MethodScore score(String displayName, int complexity, double coverage, double crap,
            boolean aboveThreshold) {
        return new MethodScore(new MethodId("com.example.X", "m", "()V", displayName, ""), complexity, coverage, crap,
                0.0, aboveThreshold);
    }
}
