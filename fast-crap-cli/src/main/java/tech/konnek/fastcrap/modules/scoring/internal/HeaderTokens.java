package tech.konnek.fastcrap.modules.scoring.internal;

import org.antlr.v4.runtime.*;

import java.util.Set;

/**
 * The token types of one lexer that come before the first code token of a file: the comments, which the marker is
 * looked for in, and what is skipped over (white space, the shebang and the PHP opening tag).
 */
public record HeaderTokens(Set<Integer> comments, Set<Integer> skipped) {

    private static final String MARKER = "@generated";

    public HeaderTokens {
        comments = Set.copyOf(comments);
        skipped = Set.copyOf(skipped);
    }

    boolean generated(Lexer lexer) {
        Token token = lexer.nextToken();
        while (comments.contains(token.getType()) || skipped.contains(token.getType())) {
            if (comments.contains(token.getType()) && token.getText().contains(MARKER)) {
                return true;
            }
            token = lexer.nextToken();
        }
        return false;
    }
}
