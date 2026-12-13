package tech.konnek.fastcrap.modules.scoring.internal.typescript;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import org.antlr.v4.runtime.*;

import java.time.Duration;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

public final class TypeScriptFunctions implements FunctionLister {

    private static final String TSX = ".tsx";

    // src/types.d.ts, src/types.d.mts
    private static final Pattern DECLARATION_FILE = Pattern.compile("\\.d\\.[mc]?ts$");

    private final Parsing<TypeScriptParser> plain;

    private final Parsing<TypeScriptParser> tsx;

    public TypeScriptFunctions(Duration parseBudget) {
        plain = parsing(TypeScriptLexer::new, parseBudget);
        tsx = parsing(input -> new TypeScriptLexer(input).withJsx(), parseBudget);
    }

    private static Parsing<TypeScriptParser> parsing(Function<CharStream, Lexer> lexer, Duration parseBudget) {
        return new Parsing<>(lexer, TypeScriptParsers::create, TypeScriptParser::program,
                TypeScriptFunctions::nesting, parseBudget);
    }

    @Override
    public boolean reads(String path) {
        return path.endsWith(".ts") || path.endsWith(TSX) || path.endsWith(".mts") || path.endsWith(".cts");
    }

    @Override
    public List<SourceFunction> functions(String path, String text) throws UnparseableSource {
        if (DECLARATION_FILE.matcher(path).find()) {
            return List.of();
        }
        return parsingFor(path).run(path, text, tree -> {
            final FunctionCollector collector = new FunctionCollector(path);
            collector.visit(tree);
            return collector.functions();
        });
    }

    private Parsing<TypeScriptParser> parsingFor(String path) {
        if (path.endsWith(TSX)) {
            return tsx;
        }
        return plain;
    }

    private static int nesting(int tokenType) {
        return switch (tokenType) {
            case TypeScriptLexer.OpenParen, TypeScriptLexer.OpenBracket, TypeScriptLexer.OpenBrace,
                    TypeScriptLexer.TemplateStringStartExpression, TypeScriptLexer.JsxOpen,
                    TypeScriptLexer.JsxOpenBrace -> 1;
            case TypeScriptLexer.CloseParen, TypeScriptLexer.CloseBracket, TypeScriptLexer.CloseBrace,
                    TypeScriptLexer.TemplateCloseBrace, TypeScriptLexer.JsxSelfClose,
                    TypeScriptLexer.JsxClosingTagOpen, TypeScriptLexer.JsxCloseBrace -> -1;
            default -> 0;
        };
    }
}
