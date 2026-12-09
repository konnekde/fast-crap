package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.ClassFilter;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class ClassPatterns {

    // "**", "*" or "?" in a glob such as com.example.**
    private static final Pattern WILDCARD = Pattern.compile("\\*\\*|\\*|\\?");

    private static final Map<String, String> REGEX_OF = Map.of("**", ".*", "*", "[^.]*", "?", "[^.]");

    private ClassPatterns() {
    }

    static boolean accepts(ClassFilter filter, String className) {
        final boolean included = filter.includes().isEmpty()
                || filter.includes().stream().anyMatch(glob -> matches(glob, className));
        return included && filter.excludes().stream().noneMatch(glob -> matches(glob, className));
    }

    private static boolean matches(String glob, String className) {
        final Matcher wildcards = WILDCARD.matcher(glob);
        final StringBuilder regex = new StringBuilder();
        int literalStart = 0;
        while (wildcards.find()) {
            regex.append(Pattern.quote(glob.substring(literalStart, wildcards.start())))
                    .append(REGEX_OF.get(wildcards.group()));
            literalStart = wildcards.end();
        }
        regex.append(Pattern.quote(glob.substring(literalStart)));
        return Pattern.matches(regex.toString(), className);
    }
}
