package tech.konnek.fastcrap.modules.scoring;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

/** What the JavaScript scoring tests share: a source from lines, and the rows or the refusal of a project. */
final class JavaScriptProjects {

    private JavaScriptProjects() {
    }

    static String js(String... lines) {
        return String.join("\n", lines) + "\n";
    }

    static Map<String, Integer> complexities(Path dir, String file, String source) throws Exception {
        final String shown = dir.resolve(file).toString();
        return IstanbulProject.at(dir).file(file, source).istanbul().score(30.0).scores().stream()
                .collect(Collectors.toMap(score -> score.id().displayName().substring(shown.length()),
                        MethodScore::complexity));
    }

    static Map<String, Integer> complexities(Path dir, String source) throws Exception {
        return complexities(dir, "src/a.js", source);
    }

    static final String BROKEN_AT_LINE_2_COLUMN_16 = js(
            "function ok() { return 1; }",
            "const abcd = 1 2;");

    static ScoringResult scoreBrokenBesideAGoodFile(Path dir, double threshold) throws Exception {
        return IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).file("src/broken.js", BROKEN_AT_LINE_2_COLUMN_16)
                .istanbul().score(threshold);
    }

    static ScoringResult scoreAlone(Path dir, String source) throws IOException, InvalidInput {
        return IstanbulProject.at(dir).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).file("src/deep.js", source).istanbul().score(30.0);
    }
}
