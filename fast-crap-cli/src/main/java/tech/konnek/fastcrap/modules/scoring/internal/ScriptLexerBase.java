package tech.konnek.fastcrap.modules.scoring.internal;

import org.antlr.v4.runtime.*;

import java.util.*;

/**
 * What the JavaScript and the TypeScript lexer share: whether a slash starts a regular expression, whether the code
 * is strict, which brace closes a template expression, and the switch between the code and the JSX modes. The token
 * types differ per generated lexer, so the grammar's own base class passes them in.
 */
public abstract class ScriptLexerBase extends Lexer {

    private static final Set<String> DIRECTIVES = Set.of("\"use strict\"", "'use strict'");

    private static final Set<String> OPENERS = Set.of("(", "[");

    private final Deque<Boolean> scopeStrictModes = new ArrayDeque<>();

    private final Deque<Integer> templateDepthStack = new ArrayDeque<>();

    private final Deque<Integer> jsxExpressionDepths = new ArrayDeque<>();

    private final Deque<Integer> openElements = new ArrayDeque<>();

    private final LexerTokens tokens;

    private Token lastToken;

    private Token beforeLastToken;

    private boolean useStrictCurrent;

    private boolean closingTag;

    private int currentDepth;

    protected ScriptLexerBase(CharStream input, LexerTokens tokens) {
        super(input);
        this.tokens = tokens;
    }

    protected boolean isStartOfFile() {
        return lastToken == null;
    }

    protected boolean isStrictMode() {
        return useStrictCurrent;
    }

    protected boolean isInTemplateString() {
        return !templateDepthStack.isEmpty() && templateDepthStack.peek() == currentDepth;
    }

    @Override
    public Token nextToken() {
        final Token next = super.nextToken();
        if (next.getChannel() == Token.DEFAULT_CHANNEL) {
            beforeLastToken = lastToken;
            lastToken = next;
        }
        return next;
    }

    protected void processOpenBrace() {
        currentDepth++;
        useStrictCurrent = !scopeStrictModes.isEmpty() && scopeStrictModes.peek();
        scopeStrictModes.push(useStrictCurrent);
    }

    protected void processCloseBrace() {
        final Boolean closed = scopeStrictModes.poll();
        useStrictCurrent = closed != null && closed;
        currentDepth--;
    }

    protected void processTemplateOpenBrace() {
        currentDepth++;
        templateDepthStack.push(currentDepth);
    }

    protected void processTemplateCloseBrace() {
        templateDepthStack.pop();
        currentDepth--;
    }

    protected void processStringLiteral() {
        if (startsScope() && DIRECTIVES.contains(getText())) {
            scopeStrictModes.poll();
            useStrictCurrent = true;
            scopeStrictModes.push(true);
        }
    }

    private boolean startsScope() {
        return lastToken == null || lastToken.getType() == tokens.openBrace();
    }

    protected boolean isRegexPossible() {
        return lastToken == null || !(endsOperand(lastToken) || isMemberName(lastToken));
    }

    private boolean isMemberName(Token name) {
        return isOneOf(beforeLastToken, tokens.memberAccess()) && !OPENERS.contains(name.getText());
    }

    protected boolean isJsxTagPossible() {
        return isRegexPossible();
    }

    protected boolean endsOperand(Token token) {
        return isOneOf(token, tokens.endsOperand());
    }

    protected Token lastToken() {
        return lastToken;
    }

    protected Token beforeLastToken() {
        return beforeLastToken;
    }

    protected boolean isInJsxExpression() {
        return !jsxExpressionDepths.isEmpty() && jsxExpressionDepths.peek() == currentDepth;
    }

    protected void processJsxOpenBrace() {
        currentDepth++;
        jsxExpressionDepths.push(currentDepth);
    }

    protected void processJsxCloseBrace() {
        jsxExpressionDepths.pop();
        currentDepth--;
    }

    protected void startJsxTree() {
        openElements.push(0);
        closingTag = false;
    }

    protected void startJsxChildTag() {
        closingTag = false;
    }

    protected void startJsxClosingTag() {
        closingTag = true;
    }

    protected void endJsxTag() {
        if (closingTag) {
            closeJsxElement();
            return;
        }
        openElements.push(openElements.pop() + 1);
        mode(tokens.jsxTextMode());
    }

    protected void endSelfClosingJsxTag() {
        if (openElements.peek() == 0) {
            endJsxTree();
            return;
        }
        mode(tokens.jsxTextMode());
    }

    private void closeJsxElement() {
        final int open = openElements.pop() - 1;
        if (open == 0) {
            leaveJsxTree();
            return;
        }
        openElements.push(open);
        mode(tokens.jsxTextMode());
    }

    private void endJsxTree() {
        openElements.pop();
        leaveJsxTree();
    }

    private void leaveJsxTree() {
        closingTag = false;
        popMode();
    }

    private static boolean isOneOf(Token token, Set<Integer> types) {
        return token != null && types.contains(token.getType());
    }
}
