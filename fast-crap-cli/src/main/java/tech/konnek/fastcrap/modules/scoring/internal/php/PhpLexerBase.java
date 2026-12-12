/*
PHP grammar.
The MIT License (MIT).
Copyright (c) 2015-2019, Ivan Kochurkin (kvanttt@gmail.com), Positive Technologies.
Copyright (c) 2019, Thierry Marianne (thierry.marianne@weaving-the-web.org)

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in
all copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
THE SOFTWARE.
*/

package tech.konnek.fastcrap.modules.scoring.internal.php;

import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.CommonToken;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.Token;

import java.util.Set;

/**
 * The lexer methods the PHP grammar calls from its actions and predicates, and the tokens it rewrites: a closing
 * tag ends a statement, a heredoc ends with its identifier.
 */
public abstract class PhpLexerBase extends Lexer {

    private static final Set<Integer> ENDS_A_STATEMENT = Set.of(PhpLexer.SemiColon, PhpLexer.Colon,
            PhpLexer.OpenCurlyBracket, PhpLexer.CloseCurlyBracket);

    private static final int HEREDOC_OPENER_LENGTH = "<<<".length();

    private static final String SEMICOLON = ";";

    protected boolean scriptTag;

    protected boolean styleTag;

    private String heredocIdentifier;

    private int prevTokenType;

    private String htmlNameText;

    private boolean phpScript;

    private boolean insideString;

    public PhpLexerBase(CharStream input) {
        super(input);
    }

    @Override
    public Token nextToken() {
        final CommonToken token = (CommonToken) super.nextToken();
        switch (token.getType()) {
            case PhpLexer.PHPEnd, PhpLexer.PHPEndSingleLineComment -> endPhp(token);
            case PhpLexer.HtmlName -> htmlNameText = token.getText();
            case PhpLexer.HtmlDoubleQuoteString -> noteLanguage(token);
            default -> {
                return afterOther(token);
            }
        }
        return token;
    }

    private void endPhp(CommonToken token) {
        if (_mode == PhpLexer.SingleLineCommentMode) {
            popMode();
        }
        popMode();
        if ("</script>".equals(token.getText())) {
            phpScript = false;
            token.setType(PhpLexer.HtmlScriptClose);
        } else if (ENDS_A_STATEMENT.contains(prevTokenType)) {
            token.setChannel(PhpLexer.SkipChannel);
        } else {
            token.setType(PhpLexer.SemiColon);
        }
    }

    private void noteLanguage(CommonToken token) {
        if ("php".equals(token.getText()) && "language".equals(htmlNameText)) {
            phpScript = true;
        }
    }

    private CommonToken afterOther(CommonToken token) {
        if (_mode == PhpLexer.HereDoc) {
            return inHeredoc(token);
        }
        if (_mode == PhpLexer.PHP && _channel != HIDDEN) {
            prevTokenType = token.getType();
        }
        return token;
    }

    private CommonToken inHeredoc(CommonToken token) {
        return switch (token.getType()) {
            case PhpLexer.StartHereDoc, PhpLexer.StartNowDoc -> opened(token);
            case PhpLexer.HereDocText -> endsHeredoc(token.getText()) ? closed(token) : token;
            default -> token;
        };
    }

    private CommonToken opened(CommonToken token) {
        heredocIdentifier = token.getText().substring(HEREDOC_OPENER_LENGTH).trim().replace("'", "");
        return token;
    }

    private CommonToken closed(CommonToken token) {
        popMode();
        final String identifier = identifierIn(token.getText());
        if (token.getText().trim().endsWith(SEMICOLON)) {
            return new CommonToken(PhpLexer.SemiColon, identifier + SEMICOLON + "\n");
        }
        final CommonToken following = (CommonToken) super.nextToken();
        following.setText(identifier + "\n" + SEMICOLON);
        return following;
    }

    private boolean endsHeredoc(String line) {
        return identifierIn(line).equals(heredocIdentifier);
    }

    private static String identifierIn(String line) {
        final String trimmed = line.trim();
        return trimmed.endsWith(SEMICOLON) ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    protected boolean isNewLineOrStart(int pos) {
        return _input.LA(pos) <= 0 || _input.LA(pos) == '\r' || _input.LA(pos) == '\n';
    }

    protected void pushModeOnHtmlClose() {
        popMode();
        if (scriptTag) {
            pushMode(phpScript ? PhpLexer.PHP : PhpLexer.SCRIPT);
            scriptTag = false;
        } else if (styleTag) {
            pushMode(PhpLexer.STYLE);
            styleTag = false;
        }
    }

    protected boolean hasPhpScriptTag() {
        return phpScript;
    }

    protected void popModeOnCurlyBracketClose() {
        if (insideString) {
            insideString = false;
            setChannel(PhpLexer.SkipChannel);
            popMode();
        }
    }

    protected boolean shouldPushHereDocMode(int pos) {
        return _input.LA(pos) == '\r' || _input.LA(pos) == '\n';
    }

    protected boolean isCurlyDollar(int pos) {
        return _input.LA(pos) == '$';
    }

    protected void setInsideString() {
        insideString = true;
    }
}
