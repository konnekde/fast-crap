package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClassPatternsTest {

    private static final double THRESHOLD = 30.0;

    @TempDir
    Path dir;

    @ParameterizedTest(name = "{0}")
    @MethodSource("acceptedRows")
    void a_class_the_filter_accepts_is_scored(String label, List<String> includes, List<String> excludes,
                                              String className) throws Exception {
        final ScoringResult result = FixtureBuild.compileClassNamed(dir, className)
                .scoreWithoutCoverage(THRESHOLD, new ClassFilter(includes, excludes));

        assertEquals(List.of(className), result.scores().stream().map(score -> score.id().className())
                .distinct().toList());
    }

    static Stream<Arguments> acceptedRows() {
        return Stream.of(
                Arguments.of("no includes and no excludes accept everything", List.of(), List.of(), "a.B"),
                Arguments.of("** matches across packages", List.of("com.example.**"), List.of(), "com.example.x.Y"),
                Arguments.of("* matches within the last segment", List.of("com.example.*"), List.of(),
                        "com.example.Y"),
                Arguments.of("? matches one character", List.of("a.?"), List.of(), "a.B"),
                Arguments.of("$ is a literal character", List.of("com.example.Order$Line"), List.of(),
                        "com.example.Order$Line"),
                Arguments.of("a second include can match", List.of("x.**", "com.example.**"), List.of(),
                        "com.example.Y"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refusedRows")
    void a_class_the_filter_refuses_is_not_scored(String label, List<String> includes, List<String> excludes,
                                                  String className) throws Exception {
        final FixtureBuild build = FixtureBuild.compileClassNamed(dir, className);

        final String message = assertThrows(InvalidInput.class,
                () -> build.scoreWithoutCoverage(THRESHOLD, new ClassFilter(includes, excludes))).getMessage();

        assertEquals("fast-crap: no methods to score in " + build.classes(), message);
    }

    static Stream<Arguments> refusedRows() {
        return Stream.of(
                Arguments.of("an exclude wins", List.of(), List.of("**.generated.**"), "a.generated.B"),
                Arguments.of("* does not cross a package", List.of("com.example.*"), List.of(), "com.example.x.Y"),
                Arguments.of("? does not match two characters", List.of("a.?"), List.of(), "a.BC"),
                Arguments.of("an exclude with * covers a nested class", List.of(), List.of("com.example.Order*"),
                        "com.example.Order$Line"),
                Arguments.of("an exclude beats a matching include", List.of("com.example.**"),
                        List.of("com.example.Order"), "com.example.Order"),
                Arguments.of("a glob matches the whole name", List.of("example.*"), List.of(), "com.example.Order"),
                Arguments.of(". is a literal character", List.of("a.B"), List.of(), "aXB"));
    }
}
