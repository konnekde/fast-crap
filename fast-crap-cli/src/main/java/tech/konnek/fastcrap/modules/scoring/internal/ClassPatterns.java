package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.ClassFilter;

import java.util.Map;
import java.util.regex.*;

final class ClassPatterns {

    private static final String DOUBLE_STAR = "**";

    private static final String ANY_CHARACTERS = ".*";

    private static final Syntax CLASS_NAMES = new Syntax(
            // "**", "*" or "?" in a glob such as com.example.**
            Pattern.compile("\\*\\*|\\*|\\?"), Map.of(DOUBLE_STAR, ANY_CHARACTERS, "*", "[^.]*", "?", "[^.]"));

    private static final Syntax PATHS = new Syntax(
            // "**/" at the start of a segment, as in src/**/a.ts, or a "**", "*" or "?"
            Pattern.compile("(?<![^/])\\*\\*/|\\*\\*|\\*|\\?"),
            Map.of("**/", "(?:.*/)?", DOUBLE_STAR, ANY_CHARACTERS, "*", "[^/]*", "?", "[^/]"));

    private ClassPatterns() {
    }

    static boolean accepts(ClassFilter filter, String className) {
        return accepts(filter, className, CLASS_NAMES);
    }

    static boolean acceptsPath(ClassFilter filter, String path) {
        return accepts(filter, path, PATHS);
    }

    private static boolean accepts(ClassFilter filter, String name, Syntax syntax) {
        final boolean included = filter.includes().isEmpty()
                || filter.includes().stream().anyMatch(glob -> matches(glob, name, syntax));
        return included && filter.excludes().stream().noneMatch(glob -> matches(glob, name, syntax));
    }

    private static boolean matches(String glob, String name, Syntax syntax) {
        final Matcher wildcards = syntax.wildcard().matcher(glob);
        final StringBuilder regex = new StringBuilder();
        int literalStart = 0;
        while (wildcards.find()) {
            regex.append(Pattern.quote(glob.substring(literalStart, wildcards.start())))
                    .append(syntax.regexOf().get(wildcards.group()));
            literalStart = wildcards.end();
        }
        regex.append(Pattern.quote(glob.substring(literalStart)));
        return Pattern.matches(regex.toString(), name);
    }

    private record Syntax(Pattern wildcard, Map<String, String> regexOf) {
    }
}
