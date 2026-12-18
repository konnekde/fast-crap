package tech.konnek.fastcrap.modules.scoring.internal.vue;

import java.util.*;
import java.util.regex.*;

/**
 * The languages of one .vue text's root-level script blocks, and that text with everything outside the script
 * bodies blanked.
 */
record ScriptBlocks(Set<String> languages, String blanked) {

    private static final String SCRIPT = "script";

    private static final String TEMPLATE = "template";

    private static final String HTML = "html";

    private static final String SELF_CLOSING = "/>";

    private static final String CLOSING = "</";

    // the attributes of a start tag, up to its first > outside quotes: ` setup generic="T extends A<B>">`
    private static final String ATTRIBUTES = "(?:[^>\"']++|\"[^\"]*+\"|'[^']*+')*+>";

    // <!-- x -->, <script setup lang="ts" generic="T extends Record<string, unknown>">
    private static final Pattern START_TAG = Pattern.compile("<!--.*?(?:-->|\\z)|<([^\\s/>!]+)" + ATTRIBUTES,
            Pattern.DOTALL);

    // <!-- </template> -->, <template #x>, <template #x/>, </template>
    private static final Pattern MARKUP = Pattern.compile(
            "<!--.*?-->|<template(?=[\\s/>])" + ATTRIBUTES + "|</template(?=[\\s>])", Pattern.DOTALL);

    // <script src="./a.js">
    private static final Pattern SRC = Pattern.compile("\\ssrc\\s*=\\s*(?:\"[^\"]|'[^']|[^\\s\"'>])");

    // <script setup lang="ts">, <script lang=ts>
    private static final Pattern LANG = Pattern.compile("\\slang\\s*=\\s*[\"']?([^\\s\"'>]+)");

    static ScriptBlocks of(String text) {
        final char[] blanked = spaced(text);
        final Set<String> languages = new LinkedHashSet<>();
        final Matcher tag = START_TAG.matcher(text);
        int at = 0;
        while (tag.find(at)) {
            at = hasBody(tag) ? bodyEnd(text, tag, blanked, languages) : tag.end();
        }
        return new ScriptBlocks(languages, new String(blanked));
    }

    private static int bodyEnd(String text, Matcher tag, char[] blanked, Set<String> languages) {
        return switch (tag.group(1)) {
            case SCRIPT -> scriptEnd(text, tag, blanked, languages);
            case TEMPLATE -> HTML.equals(language(tag.group(), HTML))
                    ? templateEnd(text, tag.end()) : closing(text, TEMPLATE, tag.end());
            default -> closing(text, tag.group(1), tag.end());
        };
    }

    private static int scriptEnd(String text, Matcher tag, char[] blanked, Set<String> languages) {
        final int end = closing(text, SCRIPT, tag.end());
        if (!SRC.matcher(tag.group()).find()) {
            languages.add(language(tag.group(), "js"));
            text.getChars(tag.end(), end, blanked, tag.end());
        }
        return end;
    }

    private static boolean hasBody(Matcher tag) {
        return tag.group(1) != null && !tag.group().endsWith(SELF_CLOSING);
    }

    private static int templateEnd(String text, int from) {
        final Matcher markup = MARKUP.matcher(text);
        int depth = 1;
        int at = from;
        while (markup.find(at)) {
            depth += nesting(markup.group());
            if (depth == 0) {
                return markup.start();
            }
            at = markup.end();
        }
        return text.length();
    }

    private static int nesting(String markup) {
        if (markup.startsWith("<!--") || markup.endsWith(SELF_CLOSING)) {
            return 0;
        }
        return markup.startsWith(CLOSING) ? -1 : 1;
    }

    // </script>, </script >
    private static int closing(String text, String name, int from) {
        final Matcher end = Pattern.compile(CLOSING + Pattern.quote(name) + "(?=[\\s>])").matcher(text);
        return end.find(from) ? end.start() : text.length();
    }

    private static String language(String startTag, String fallback) {
        final Matcher lang = LANG.matcher(startTag);
        return lang.find() ? lang.group(1) : fallback;
    }

    private static char[] spaced(String text) {
        final char[] spaced = text.toCharArray();
        for (int at = 0; at < spaced.length; at++) {
            if (spaced[at] != '\n') {
                spaced[at] = ' ';
            }
        }
        return spaced;
    }
}
