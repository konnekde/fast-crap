package tech.konnek.fastcrap.modules.scoring;

import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

/** What the TypeScript scoring tests share: a source from lines, the rows of a project, a file beside a good one. */
final class TypeScriptProjects {

    static final String ONE = IstanbulProject.THIN_TYPESCRIPT_SOURCE;

    static final List<IstanbulProject.Hit> THIN_COVERAGE = IstanbulProject.THIN_TYPESCRIPT_COVERAGE;

    private TypeScriptProjects() {
    }

    static String ts(String... lines) {
        return String.join("\n", lines) + "\n";
    }

    static Map<String, Integer> complexities(Path dir, String file, String source) throws Exception {
        final String shown = dir.resolve(file).toString();
        return IstanbulProject.at(dir).file(file, source).istanbul().score(30.0).scores().stream()
                .collect(Collectors.toMap(score -> score.id().displayName().substring(shown.length()),
                        MethodScore::complexity));
    }

    static ScoringResult scoreBeside(Path dir, String file, String source) throws Exception {
        return IstanbulProject.at(dir).file("src/one.ts", ONE).istanbul(THIN_COVERAGE).file(file, source)
                .istanbul().score(30.0);
    }

    static String notParsedWarning(Path dir, String file, String position, String reason) {
        return "fast-crap: cannot parse " + dir.resolve(file) + ":" + position + " (" + reason
                + "); scored as 10 x the threshold -- exclude it with --exclude";
    }
}
