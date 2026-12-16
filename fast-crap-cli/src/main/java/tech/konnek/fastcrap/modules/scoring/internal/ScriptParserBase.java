package tech.konnek.fastcrap.modules.scoring.internal;

import org.antlr.v4.runtime.*;

/**
 * What the JavaScript and the TypeScript parser share; the grammars call these from predicates, so the names start
 * with a lower case letter like the parser rules.
 */
public abstract class ScriptParserBase extends Parser {

    private static final String LINE_FEED = "\n";

    private final ParserTokens tokens;

    protected ScriptParserBase(TokenStream input, ParserTokens tokens) {
        super(input);
        this.tokens = tokens;
    }

    /**
     * Whether the next token value equals to @param str
     */
    protected boolean n(String str) {
        return _input.LT(1).getText().equals(str);
    }

    protected boolean notLineTerminator() {
        return !lineTerminatorAhead();
    }

    protected boolean notOpenBraceAndNotFunction() {
        int nextTokenType = _input.LT(1).getType();
        return nextTokenType != tokens.openBrace() && nextTokenType != tokens.function();
    }

    protected boolean closeBrace() {
        return _input.LT(1).getType() == tokens.closeBrace();
    }

    /**
     * Whether a line terminator, or a multi line comment that contains one, comes before the current token with
     * at most whitespace between them.
     */
    protected boolean lineTerminatorAhead() {
        final int index = getCurrentToken().getTokenIndex();
        final Token before = tokenAt(index - 1);
        return before != null && before.getChannel() == Lexer.HIDDEN
                && breaksLine(before.getType() == tokens.whiteSpaces() ? tokenAt(index - 2) : before);
    }

    protected boolean lineBreakBefore(Token token) {
        for (int i = token.getTokenIndex() - 1; i >= 0 && _input.get(i).getChannel() == Lexer.HIDDEN; i--) {
            if (_input.get(i).getText().contains(LINE_FEED)) {
                return true;
            }
        }
        return false;
    }

    private Token tokenAt(int index) {
        return index < 0 ? null : _input.get(index);
    }

    private boolean breaksLine(Token token) {
        return token != null && (isLineTerminator(token) || isMultiLineCommentWithBreak(token));
    }

    private boolean isLineTerminator(Token token) {
        return token.getType() == tokens.lineTerminator();
    }

    private boolean isMultiLineCommentWithBreak(Token token) {
        return token.getType() == tokens.multiLineComment()
                && (token.getText().contains("\r") || token.getText().contains(LINE_FEED));
    }
}
