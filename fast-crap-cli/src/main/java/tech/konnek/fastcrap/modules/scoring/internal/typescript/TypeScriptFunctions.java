package tech.konnek.fastcrap.modules.scoring.internal.typescript;

import tech.konnek.fastcrap.modules.scoring.internal.FunctionLister;
import tech.konnek.fastcrap.modules.scoring.internal.Parsing;
import tech.konnek.fastcrap.modules.scoring.internal.SourceFunction;
import tech.konnek.fastcrap.modules.scoring.internal.UnparseableSource;

import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

public final class TypeScriptFunctions implements FunctionLister {

    // src/types.d.ts, src/types.d.mts
    private static final Pattern DECLARATION_FILE = Pattern.compile("\\.d\\.[mc]?ts$");

    private final Parsing<TypeScriptParser> parsing;

    public TypeScriptFunctions(Duration parseBudget) {
        parsing = new Parsing<>(TypeScriptLexer::new, TypeScriptParsers::create, TypeScriptParser::program,
                TypeScriptFunctions::nesting, parseBudget);
    }

    @Override
    public boolean reads(String path) {
        return path.endsWith(".ts") || path.endsWith(".mts") || path.endsWith(".cts");
    }

    @Override
    public List<SourceFunction> functions(String path, String text) throws UnparseableSource {
        if (DECLARATION_FILE.matcher(path).find()) {
            return List.of();
        }
        return parsing.run(path, text, tree -> {
            final FunctionCollector collector = new FunctionCollector(path);
            collector.visit(tree);
            return collector.functions();
        });
    }

    private static int nesting(int tokenType) {
        return switch (tokenType) {
            case TypeScriptLexer.OpenParen, TypeScriptLexer.OpenBracket, TypeScriptLexer.OpenBrace,
                    TypeScriptLexer.TemplateStringStartExpression -> 1;
            case TypeScriptLexer.CloseParen, TypeScriptLexer.CloseBracket, TypeScriptLexer.CloseBrace,
                    TypeScriptLexer.TemplateCloseBrace -> -1;
            default -> 0;
        };
    }
}
