package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.modules.scoring.internal.*;
import tech.konnek.fastcrap.modules.scoring.internal.clover.CloverFormat;
import tech.konnek.fastcrap.modules.scoring.internal.cobertura.CoberturaFormat;
import tech.konnek.fastcrap.modules.scoring.internal.istanbul.IstanbulFormat;
import tech.konnek.fastcrap.modules.scoring.internal.javascript.JavaScriptFunctions;
import tech.konnek.fastcrap.modules.scoring.internal.php.PhpFunctions;
import tech.konnek.fastcrap.modules.scoring.internal.typescript.TypeScriptFunctions;
import tech.konnek.fastcrap.modules.scoring.internal.vue.VueScripts;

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
        final FunctionLister javaScript = new JavaScriptFunctions(parseBudget);
        final FunctionLister typeScript = new TypeScriptFunctions(parseBudget);
        return sourceScoring(new FunctionListers(List.of(new PhpFunctions(parseBudget), javaScript, typeScript,
                new VueScripts(javaScript, typeScript, TypeScriptFunctions.withJsx(parseBudget)))));
    }

    static SourceScoring sourceScoring(FunctionLister lister) {
        return new SourceCrapScoring(new CoverageReaders(List.of(new CloverFormat(), new IstanbulFormat(),
                new CoberturaFormat())), lister);
    }
}
