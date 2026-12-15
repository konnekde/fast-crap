package tech.konnek.fastcrap.modules.scoring;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PathPatternsTest {

    private static final String SIBLING = "one.js";

    private static final Path HERE = Path.of("").toAbsolutePath().normalize();

    @ParameterizedTest(name = "{0}")
    @MethodSource("globs")
    void a_glob_matches_the_shown_path_of_a_file(String label, List<String> includes, List<String> excludes,
            List<String> files, List<String> kept) throws Exception {
        final Path root = Files.createTempDirectory(Path.of("target"), "paths");
        final ClassFilter filter = new ClassFilter(spelled(includes, root), spelled(excludes, root));

        final ScoringResult result = scored(IstanbulProject.at(root), files, filter, List.of());

        assertEquals(kept.stream().sorted().toList(), shownNames(result, root));
        assertEquals(List.of(), result.warnings());
    }

    static Stream<Arguments> globs() {
        return Stream.of(
                Arguments.of("a star stays inside one directory", List.of(), List.of("{t}/*/a.js"),
                        List.of("src/a.js", "src/x/a.js", SIBLING), List.of("src/x/a.js", SIBLING)),
                Arguments.of("a star matches a dot", List.of(), List.of("{t}/src/a*"),
                        List.of("src/a.js", SIBLING), List.of(SIBLING)),
                Arguments.of("a star matches a name with dots", List.of(), List.of("{t}/src/*.gen.js"),
                        List.of("src/api.gen.js", "src/api.js"), List.of("src/api.js")),
                Arguments.of("a question mark matches a dot", List.of(), List.of("{t}/src/a?js"),
                        List.of("src/a.js", SIBLING), List.of(SIBLING)),
                Arguments.of("a question mark is not the separator", List.of(), List.of("{t}/src/x?a.js"),
                        List.of("src/x/a.js", SIBLING), List.of("src/x/a.js", SIBLING)),
                Arguments.of("two stars cross directories", List.of(), List.of("{t}/**/generated/**"),
                        List.of("src/generated/api.js", SIBLING), List.of(SIBLING)),
                Arguments.of("a slash and two stars match zero directories", List.of(), List.of("{t}/**/generated/**"),
                        List.of("generated/a.js", SIBLING), List.of(SIBLING)),
                Arguments.of("two stars and a slash between names match zero directories", List.of(),
                        List.of("{t}/src/**/*.js"), List.of("src/a.js", SIBLING), List.of(SIBLING)),
                Arguments.of("a leading two stars and a slash match zero directories", List.of(),
                        List.of("**/{t}/src/a.js"), List.of("src/a.js", SIBLING), List.of(SIBLING)),
                Arguments.of("an include matches one of two", List.of("{t}/src/a/**"), List.of(),
                        List.of("src/a/x.js", "src/b/y.js", SIBLING), List.of("src/a/x.js")),
                Arguments.of("an exclude wins over an include", List.of("{t}/src/**"), List.of("{t}/src/a/**"),
                        List.of("src/a/x.js", "src/b.js", SIBLING), List.of("src/b.js")),
                Arguments.of("a dot-slash glob does not match", List.of(), List.of("./{t}/src/**"),
                        List.of("src/a.js", SIBLING), List.of("src/a.js", SIBLING)),
                Arguments.of("an absolute glob does not match a relative shown path", List.of(),
                        List.of("{wd}/{t}/src/**"), List.of("src/a.js", SIBLING), List.of("src/a.js", SIBLING)),
                Arguments.of("square brackets are literal", List.of(), List.of("{t}/src/a[1]/**"),
                        List.of("src/a[1]/b.js", SIBLING), List.of(SIBLING)),
                Arguments.of("braces are literal", List.of(), List.of("{t}/src/{a,x}/**"),
                        List.of("src/a/b.js", SIBLING), List.of("src/a/b.js", SIBLING)),
                Arguments.of("a space is literal", List.of(), List.of("{t}/my src/**"),
                        List.of("my src/b.js", SIBLING), List.of(SIBLING)),
                Arguments.of("a glob is case-sensitive", List.of(), List.of("{t}/SRC/**"),
                        List.of("src/b.js", SIBLING), List.of("src/b.js", SIBLING)),
                Arguments.of("a backslash is literal", List.of(), List.of("{t}\\src\\**"),
                        List.of("src/b.js", SIBLING), List.of("src/b.js", SIBLING)),
                Arguments.of("a glob that matches nothing leaves every file", List.of(), List.of("**/nothing/**"),
                        List.of("src/a.js", SIBLING), List.of("src/a.js", SIBLING)));
    }

    @Test
    void a_file_outside_the_working_directory_is_matched_on_its_absolute_path(@TempDir Path dir) throws Exception {
        final ClassFilter filter = new ClassFilter(List.of(), List.of("src/a.js"));

        final ScoringResult result = scored(IstanbulProject.at(dir), List.of("src/a.js", SIBLING), filter,
                List.of());

        assertEquals(List.of(dir + "/" + SIBLING + "#one", dir + "/src/a.js#one"), sortedNames(result));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("namedAndResolved")
    void a_resolved_file_is_matched_on_the_resolved_path_and_not_on_the_path_the_report_names(String label,
            String exclude, List<String> kept) throws Exception {
        final Path root = Files.createTempDirectory(Path.of("target"), "paths");
        final IstanbulProject project = IstanbulProject.at(root).file(SIBLING, IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).file("src/a.js", IstanbulProject.THIN_SOURCE);
        project.istanbulNamed("/does-not-exist/app/" + root + "/src/a.js",
                IstanbulProject.THIN_COVERAGE.toArray(IstanbulProject.Hit[]::new));

        final ScoringResult result = project.scoreReportsFiltered(
                new ClassFilter(List.of(), List.of(spelled(exclude, root))), List.of(Path.of(".")), 30.0,
                project.writeReport());

        assertEquals(kept.stream().map(name -> root + "/" + name + "#one").sorted().toList(),
                sortedNames(result));
    }

    static Stream<Arguments> namedAndResolved() {
        return Stream.of(
                Arguments.of("the resolved path matches", "{t}/src/**", List.of(SIBLING)),
                Arguments.of("the named path does not", "/does-not-exist/**", List.of("src/a.js", SIBLING)));
    }

    private static ScoringResult scored(IstanbulProject project, List<String> files, ClassFilter filter,
            List<Path> roots) throws IOException, InvalidInput {
        for (String file : files) {
            project.file(file, IstanbulProject.THIN_SOURCE).istanbul(IstanbulProject.THIN_COVERAGE);
        }
        return project.scoreReportsFiltered(filter, roots, 30.0, project.writeReport());
    }

    private static List<String> spelled(List<String> globs, Path root) {
        return globs.stream().map(glob -> spelled(glob, root)).toList();
    }

    private static String spelled(String glob, Path root) {
        return glob.replace("{t}", root.toString()).replace("{wd}", HERE.toString());
    }

    private static List<String> shownNames(ScoringResult result, Path root) {
        return result.scores().stream().map(score -> score.id().displayName())
                .map(name -> name.substring(root.toString().length() + 1, name.length() - "#one".length())).sorted()
                .toList();
    }

    private static List<String> sortedNames(ScoringResult result) {
        return result.scores().stream().map(score -> score.id().displayName()).sorted().toList();
    }
}
