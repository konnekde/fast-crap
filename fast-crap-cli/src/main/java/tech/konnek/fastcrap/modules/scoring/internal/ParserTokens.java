package tech.konnek.fastcrap.modules.scoring.internal;

/**
 * The token types of one generated script parser that {@link ScriptParserBase} looks at: the types differ per
 * grammar, so the grammar's own base class passes them in.
 */
public record ParserTokens(int openBrace, int closeBrace, int function, int whiteSpaces, int lineTerminator,
                           int multiLineComment) {
}
