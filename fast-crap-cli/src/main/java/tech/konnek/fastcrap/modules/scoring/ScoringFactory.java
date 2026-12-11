package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.modules.scoring.internal.BytecodeCrapScoring;
import tech.konnek.fastcrap.modules.scoring.internal.CoverageReaders;
import tech.konnek.fastcrap.modules.scoring.internal.FunctionListers;
import tech.konnek.fastcrap.modules.scoring.internal.SourceCrapScoring;
import tech.konnek.fastcrap.modules.scoring.internal.clover.CloverFormat;
import tech.konnek.fastcrap.modules.scoring.internal.istanbul.IstanbulFormat;
import tech.konnek.fastcrap.modules.scoring.internal.javascript.JavaScriptFunctions;
import tech.konnek.fastcrap.modules.scoring.internal.php.PhpFunctions;

import java.util.List;

public final class ScoringFactory {

    private ScoringFactory() {
    }

    public static CrapScoring scoring() {
        return new BytecodeCrapScoring();
    }

    public static SourceScoring sourceScoring() {
        return new SourceCrapScoring(new CoverageReaders(List.of(new CloverFormat(), new IstanbulFormat())),
                new FunctionListers(List.of(new PhpFunctions(), new JavaScriptFunctions())));
    }
}
