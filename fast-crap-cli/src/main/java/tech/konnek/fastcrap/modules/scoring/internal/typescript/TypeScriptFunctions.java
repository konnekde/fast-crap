package tech.konnek.fastcrap.modules.scoring.internal.typescript;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import org.antlr.v4.runtime.*;

import java.time.Duration;
import java.util.*;
import java.util.function.*;
import java.util.regex.Pattern;

public final class TypeScriptFunctions implements FunctionLister {

    private static final String TSX = ".tsx";

    // src/types.d.ts, src/types.d.mts
    private static final Pattern DECLARATION_FILE = Pattern.compile("\\.d\\.[mc]?ts$");

    private static final HeaderTokens HEADER = new HeaderTokens(
            Set.of(TypeScriptLexer.MultiLineComment, TypeScriptLexer.SingleLineComment),
            Set.of(TypeScriptLexer.WhiteSpaces, TypeScriptLexer.LineTerminator, TypeScriptLexer.HashBangLine));

    private final Parsing<TypeScriptParser> plain;

    private final Parsing<TypeScriptParser> tsx;

    private final Predicate<String> jsx;

    public TypeScriptFunctions(Duration parseBudget) {
        this(parseBudget, path -> path.endsWith(TSX));
    }

    private TypeScriptFunctions(Duration parseBudget, Predicate<String> jsx) {
        plain = parsing(TypeScriptLexer::new, parseBudget);
        tsx = parsing(input -> new TypeScriptLexer(input).withJsx(), parseBudget);
        this.jsx = jsx;
    }

    /** Reads every text as a .tsx file, whatever its path. */
    public static TypeScriptFunctions withJsx(Duration parseBudget) {
        return new TypeScriptFunctions(parseBudget, path -> true);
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
    public boolean generated(String path, String text) throws UnparseableSource {
        return parsingFor(path).generated(path, text, HEADER);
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
        if (jsx.test(path)) {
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
