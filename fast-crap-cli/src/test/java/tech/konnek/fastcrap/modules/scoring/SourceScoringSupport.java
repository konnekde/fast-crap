package tech.konnek.fastcrap.modules.scoring;

import java.util.List;

/** What the source scoring tests share: the path a report names, a filter that leaves globs out, the row names. */
final class SourceScoringSupport {

    static final String NAMED = "/does-not-exist/app";

    private SourceScoringSupport() {
    }

    static ClassFilter excluding(String... globs) {
        return new ClassFilter(List.of(), List.of(globs));
    }

    static List<String> names(ScoringResult result) {
        return result.scores().stream().map(score -> score.id().displayName()).toList();
    }

    static String skipped(String path) {
        return "fast-crap: skipped " + path + " -- not a PHP, JavaScript or TypeScript file";
    }
}
