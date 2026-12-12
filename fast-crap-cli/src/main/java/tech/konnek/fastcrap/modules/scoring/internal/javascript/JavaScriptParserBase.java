package tech.konnek.fastcrap.modules.scoring.internal.javascript;

import org.antlr.v4.runtime.*;

/**
 * All parser methods that used in grammar (n, notLineTerminator, etc.)
 * should start with lower case char similar to parser rules.
 */
public abstract class JavaScriptParserBase extends Parser {

    public JavaScriptParserBase(TokenStream input) {
        super(input);
    }

    /**
     * Short form for next(String str)
     */
    protected boolean n(String str) {
        return next(str);
    }

    /**
     * Whether the next token value equals to @param str
     */
    protected boolean next(String str) {
        return _input.LT(1).getText().equals(str);
    }

    protected boolean notLineTerminator() {
        return !lineTerminatorAhead();
    }

    protected boolean notOpenBraceAndNotFunction() {
        int nextTokenType = _input.LT(1).getType();
        return nextTokenType != JavaScriptParser.OpenBrace && nextTokenType != JavaScriptParser.Function_;
    }

    protected boolean closeBrace() {
        return _input.LT(1).getType() == JavaScriptParser.CloseBrace;
    }

    /**
     * Whether a line terminator, or a multi line comment that contains one, comes before the current token with
     * at most whitespace between them.
     */
    protected boolean lineTerminatorAhead() {
        final int index = getCurrentToken().getTokenIndex();
        final Token before = tokenAt(index - 1);
        return before != null && before.getChannel() == Lexer.HIDDEN
                && breaksLine(before.getType() == JavaScriptParser.WhiteSpaces ? tokenAt(index - 2) : before);
    }

    private Token tokenAt(int index) {
        return index < 0 ? null : _input.get(index);
    }

    private static boolean breaksLine(Token token) {
        return token != null && (token.getType() == JavaScriptParser.LineTerminator
                || token.getType() == JavaScriptParser.MultiLineComment
                && (token.getText().contains("\r") || token.getText().contains("\n")));
    }
}
