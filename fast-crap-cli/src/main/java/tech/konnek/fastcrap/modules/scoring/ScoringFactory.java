package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.modules.scoring.internal.BytecodeCrapScoring;

public final class ScoringFactory {

    private ScoringFactory() {
    }

    public static CrapScoring scoring() {
        return new BytecodeCrapScoring();
    }
}
