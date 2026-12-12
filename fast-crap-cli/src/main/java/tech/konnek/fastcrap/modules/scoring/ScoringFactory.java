package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.modules.scoring.internal.BytecodeCrapScoring;
import tech.konnek.fastcrap.modules.scoring.internal.CoverageReaders;
import tech.konnek.fastcrap.modules.scoring.internal.FunctionLister;
import tech.konnek.fastcrap.modules.scoring.internal.FunctionListers;
import tech.konnek.fastcrap.modules.scoring.internal.SourceCrapScoring;
import tech.konnek.fastcrap.modules.scoring.internal.clover.CloverFormat;
import tech.konnek.fastcrap.modules.scoring.internal.istanbul.IstanbulFormat;
import tech.konnek.fastcrap.modules.scoring.internal.javascript.JavaScriptFunctions;
import tech.konnek.fastcrap.modules.scoring.internal.php.PhpFunctions;
import tech.konnek.fastcrap.modules.scoring.internal.typescript.TypeScriptFunctions;

import java.time.Duration;
import java.util.List;

public final class ScoringFactory {

    private static final Duration PARSE_BUDGET = Duration.ofSeconds(10);

    private ScoringFactory() {
    }

    public static CrapScoring scoring() {
        return new BytecodeCrapScoring();
    }

    public static SourceScoring sourceScoring() {
        return sourceScoring(PARSE_BUDGET);
    }

    static SourceScoring sourceScoring(Duration parseBudget) {
        return sourceScoring(new FunctionListers(List.of(new PhpFunctions(parseBudget),
                new JavaScriptFunctions(parseBudget), new TypeScriptFunctions(parseBudget))));
    }

    static SourceScoring sourceScoring(FunctionLister lister) {
        return new SourceCrapScoring(new CoverageReaders(List.of(new CloverFormat(), new IstanbulFormat())),
                lister);
    }
}
