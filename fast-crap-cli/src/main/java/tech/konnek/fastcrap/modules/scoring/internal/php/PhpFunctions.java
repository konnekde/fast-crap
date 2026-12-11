package tech.konnek.fastcrap.modules.scoring.internal.php;

import tech.konnek.fastcrap.modules.scoring.internal.FunctionLister;
import tech.konnek.fastcrap.modules.scoring.internal.Parsing;
import tech.konnek.fastcrap.modules.scoring.internal.SourceFunction;
import tech.konnek.fastcrap.modules.scoring.internal.UnparseableSource;

import java.util.List;

public final class PhpFunctions implements FunctionLister {

    private static final Parsing<PhpParser> PARSING = new Parsing<>(PhpLexer::new, PhpParser::new,
            PhpParser::htmlDocument, PhpFunctions::nesting);

    @Override
    public boolean reads(String path) {
        return path.endsWith(".php");
    }

    @Override
    public List<SourceFunction> functions(String path, String text) throws UnparseableSource {
        return PARSING.run(path, text, tree -> {
            final FunctionCollector collector = new FunctionCollector(path);
            collector.visit(tree);
            return collector.functions();
        });
    }

    private static int nesting(int tokenType) {
        return switch (tokenType) {
            case PhpLexer.OpenRoundBracket, PhpLexer.OpenSquareBracket, PhpLexer.OpenCurlyBracket -> 1;
            case PhpLexer.CloseRoundBracket, PhpLexer.CloseSquareBracket, PhpLexer.CloseCurlyBracket -> -1;
            default -> 0;
        };
    }
}
