package tech.konnek.fastcrap.utils;

import java.nio.file.Path;

/** A path as fast-crap shows and matches it: '/' between the names on every operating system. */
public final class PathText {

    private static final char BACKSLASH = '\\';

    private static final char SLASH = '/';

    private PathText() {
    }

    public static String slashed(Path path) {
        return path.toString().replace(BACKSLASH, SLASH);
    }
}
