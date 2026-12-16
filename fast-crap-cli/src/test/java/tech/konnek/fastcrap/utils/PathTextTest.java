package tech.konnek.fastcrap.utils;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class PathTextTest {

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void a_path_is_shown_with_a_slash(String label, String spelled, String expected) {
        assertEquals(expected, PathText.slashed(Path.of(spelled)));
    }

    static Stream<Arguments> a_path_is_shown_with_a_slash() {
        return Stream.of(
                arguments("a relative Windows path", "src\\shape.ts", "src/shape.ts"),
                arguments("a Windows path with a drive", "D:\\a\\fast-crap\\src\\Broken.php",
                        "D:/a/fast-crap/src/Broken.php"),
                arguments("a network share", "\\\\server\\share\\a.js", "//server/share/a.js"),
                arguments("a path with both separators", "src/app\\main.ts", "src/app/main.ts"),
                arguments("a path with a slash only stays as it is", "src/shape.ts", "src/shape.ts"));
    }
}
