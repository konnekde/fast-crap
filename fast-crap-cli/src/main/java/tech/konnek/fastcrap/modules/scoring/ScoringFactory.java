package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.modules.scoring.internal.BytecodeCrapScoring;
import tech.konnek.fastcrap.modules.scoring.internal.SourceCrapScoring;
import tech.konnek.fastcrap.modules.scoring.internal.clover.CloverFormat;
import tech.konnek.fastcrap.modules.scoring.internal.php.PhpFunctions;

public final class ScoringFactory {

    private ScoringFactory() {
    }

    public static CrapScoring scoring() {
        return new BytecodeCrapScoring();
    }

    public static SourceScoring sourceScoring() {
        return new SourceCrapScoring(new CloverFormat(), new PhpFunctions());
    }
}
