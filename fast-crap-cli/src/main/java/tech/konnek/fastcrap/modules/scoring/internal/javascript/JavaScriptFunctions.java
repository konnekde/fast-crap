package tech.konnek.fastcrap.modules.scoring.internal.javascript;

import tech.konnek.fastcrap.modules.scoring.internal.FunctionLister;
import tech.konnek.fastcrap.modules.scoring.internal.Parsing;
import tech.konnek.fastcrap.modules.scoring.internal.SourceFunction;
import tech.konnek.fastcrap.modules.scoring.internal.UnparseableSource;

import java.time.Duration;
import java.util.List;

public final class JavaScriptFunctions implements FunctionLister {

    private final Parsing<JavaScriptParser> parsing;

    public JavaScriptFunctions(Duration parseBudget) {
        parsing = new Parsing<>(JavaScriptLexer::new, JavaScriptParser::new, JavaScriptParser::program,
                JavaScriptFunctions::nesting, parseBudget);
    }

    @Override
    public boolean reads(String path) {
        return path.endsWith(".js") || path.endsWith(".mjs") || path.endsWith(".cjs");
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
            case JavaScriptLexer.OpenParen, JavaScriptLexer.OpenBracket, JavaScriptLexer.OpenBrace,
                    JavaScriptLexer.TemplateStringStartExpression -> 1;
            case JavaScriptLexer.CloseParen, JavaScriptLexer.CloseBracket, JavaScriptLexer.CloseBrace,
                    JavaScriptLexer.TemplateCloseBrace -> -1;
            default -> 0;
        };
    }
}
