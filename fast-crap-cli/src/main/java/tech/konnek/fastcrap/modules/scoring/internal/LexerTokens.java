package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.Set;

/**
 * The token types of one generated script lexer that {@link ScriptLexerBase} looks at: the types differ per
 * grammar, so the grammar's own base class passes them in.
 */
public record LexerTokens(Set<Integer> endsOperand, Set<Integer> memberAccess, int openBrace, int jsxTextMode) {

    public LexerTokens {
        endsOperand = Set.copyOf(endsOperand);
        memberAccess = Set.copyOf(memberAccess);
    }
}
