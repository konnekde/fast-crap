package tech.konnek.fastcrap.modules.scoring.internal.javascript;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.ATN;

/**
 * The parser methods the JavaScript grammar calls from its predicates.
 */
public abstract class JavaScriptParserBase extends ScriptParserBase {

    private static final ParserTokens TOKENS = new ParserTokens(JavaScriptParser.OpenBrace,
            JavaScriptParser.CloseBrace, JavaScriptParser.Function_, JavaScriptParser.WhiteSpaces,
            JavaScriptParser.LineTerminator, JavaScriptParser.MultiLineComment);

    private static final int CONTINUE_LOOP = 1;

    private static final int EXIT_LOOP = 2;

    public JavaScriptParserBase(TokenStream input) {
        super(input, TOKENS);
    }

    /**
     * Which way the operator loop after an expression goes without lookahead: a call or an index on the same line
     * continues it, the arguments of {@code new} end it, anything else is left to the prediction.
     */
    protected int operatorLoopAlternative(ParserRuleContext operand) {
        return switch (_input.LA(1)) {
            case JavaScriptParser.OpenBracket -> notLineTerminator() ? CONTINUE_LOOP : ATN.INVALID_ALT_NUMBER;
            case JavaScriptParser.OpenParen -> parenthesisAlternative(operand);
            default -> ATN.INVALID_ALT_NUMBER;
        };
    }

    private int parenthesisAlternative(ParserRuleContext operand) {
        if (operand.getParent() instanceof JavaScriptParser.NewExpressionContext) {
            return EXIT_LOOP;
        }
        return notLineTerminator() ? CONTINUE_LOOP : ATN.INVALID_ALT_NUMBER;
    }
}
