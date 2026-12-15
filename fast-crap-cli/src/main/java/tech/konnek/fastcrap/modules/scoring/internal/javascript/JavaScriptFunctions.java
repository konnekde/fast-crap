package tech.konnek.fastcrap.modules.scoring.internal.javascript;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import java.time.Duration;
import java.util.*;

public final class JavaScriptFunctions implements FunctionLister {

    private static final HeaderTokens HEADER = new HeaderTokens(
            Set.of(JavaScriptLexer.MultiLineComment, JavaScriptLexer.SingleLineComment),
            Set.of(JavaScriptLexer.WhiteSpaces, JavaScriptLexer.LineTerminator, JavaScriptLexer.HashBangLine));

    private final Parsing<JavaScriptParser> parsing;

    public JavaScriptFunctions(Duration parseBudget) {
        parsing = new Parsing<>(JavaScriptLexer::new, JavaScriptParsers::create, JavaScriptParser::program,
                JavaScriptFunctions::nesting, parseBudget);
    }

    @Override
    public boolean reads(String path) {
        return path.endsWith(".js") || path.endsWith(".jsx") || path.endsWith(".mjs") || path.endsWith(".cjs");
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
            case JavaScriptLexer.OpenParen, JavaScriptLexer.OpenBracket, JavaScriptLexer.OpenBrace,
                    JavaScriptLexer.TemplateStringStartExpression, JavaScriptLexer.JsxOpen,
                    JavaScriptLexer.JsxOpenBrace -> 1;
            case JavaScriptLexer.CloseParen, JavaScriptLexer.CloseBracket, JavaScriptLexer.CloseBrace,
                    JavaScriptLexer.TemplateCloseBrace, JavaScriptLexer.JsxSelfClose,
                    JavaScriptLexer.JsxClosingTagOpen, JavaScriptLexer.JsxCloseBrace -> -1;
            default -> 0;
        };
    }
}
