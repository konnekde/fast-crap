package tech.konnek.fastcrap.modules.scoring.internal.php;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import java.time.Duration;
import java.util.*;

public final class PhpFunctions implements FunctionLister {

    private static final HeaderTokens HEADER = new HeaderTokens(
            Set.of(PhpLexer.MultiLineComment, PhpLexer.Comment),
            Set.of(PhpLexer.SeaWhitespace, PhpLexer.Shebang, PhpLexer.PHPStart, PhpLexer.Whitespace,
                    PhpLexer.SingleLineComment, PhpLexer.ShellStyleComment, PhpLexer.CommentEnd));

    private final Parsing<PhpParser> parsing;

    public PhpFunctions(Duration parseBudget) {
        parsing = new Parsing<>(PhpLexer::new, PhpParser::new, PhpParser::htmlDocument, PhpFunctions::nesting,
                parseBudget);
    }

    @Override
    public boolean reads(String path) {
        return path.endsWith(".php");
    }

    @Override
    public boolean generated(String path, String text) throws UnparseableSource {
        return parsing.generated(path, text, HEADER);
    }

    @Override
    public List<SourceFunction> functions(String path, String text) throws UnparseableSource {
        return parsing.run(path, text, tree -> {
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
