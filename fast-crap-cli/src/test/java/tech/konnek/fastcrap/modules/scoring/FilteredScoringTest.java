package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.Jars;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FilteredScoringTest {

    private static final double THRESHOLD = 30.0;

    private static final ClassFilter WITHOUT_TINY = new ClassFilter(List.of(), List.of("com.example.Tiny"));

    @TempDir
    Path dir;

    private static List<String> scoredClasses(ScoringResult result) {
        return result.scores().stream().map(score -> score.id().className()).distinct().toList();
    }

    @Test
    void an_excluded_class_compiled_for_an_old_release_is_not_read() throws Exception {
        final Path old = FixtureBuild.compile(dir.resolve("old"), 17, "fixtures/Tiny.java").classes();
        final FixtureBuild alpha = FixtureBuild.compile(dir.resolve("alpha"), "staleness/v1/Alpha.java")
                .run("com.example.Alpha", "go");

        final ScoringResult result = FixtureBuild.scoreTogether(List.of(old, alpha.classes()),
                List.of(alpha.exec()), THRESHOLD, WITHOUT_TINY);

        assertEquals(List.of("com.example.Alpha"), scoredClasses(result));
    }

    @Test
    void an_excluded_class_changed_and_recompiled_after_the_coverage_was_recorded_is_not_checked()
            throws Exception {
        final Path recordedAgainstFirstBuild = FixtureBuild.compile(dir.resolve("first"), "staleness/v1/Alpha.java")
                .run("com.example.Alpha", "go").exec();
        final Path current = FixtureBuild.compile(dir.resolve("current"), "fixtures/Tiny.java",
                "staleness/v2/Alpha.java").classes();
        final ClassFilter withoutAlpha = new ClassFilter(List.of(), List.of("com.example.Alpha"));

        final ScoringResult result = FixtureBuild.scoreTogether(List.of(current),
                List.of(recordedAgainstFirstBuild), THRESHOLD, withoutAlpha);

        assertEquals(List.of("com.example.Tiny"), scoredClasses(result));
    }

    @Test
    void an_excluded_class_in_a_jar_is_not_read() throws Exception {
        final Path old = FixtureBuild.compile(dir.resolve("old"), 17, "fixtures/Tiny.java").classes();
        final Path jar = Jars.pack(dir.resolve("lib/old.jar"), old);
        final FixtureBuild alpha = FixtureBuild.compile(dir.resolve("alpha"), "staleness/v1/Alpha.java")
                .run("com.example.Alpha", "go");

        final ScoringResult result = FixtureBuild.scoreTogether(List.of(jar, alpha.classes()),
                List.of(alpha.exec()), THRESHOLD, WITHOUT_TINY);

        assertEquals(List.of("com.example.Alpha"), scoredClasses(result));
    }
}
