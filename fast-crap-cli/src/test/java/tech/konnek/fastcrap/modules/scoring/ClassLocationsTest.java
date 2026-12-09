package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.Jars;
import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ClassLocationsTest {

    private static final double THRESHOLD = 30.0;

    @TempDir
    Path dir;

    @Test
    void classes_from_a_directory_and_from_a_jar_are_scored_together() throws Exception {
        final FixtureBuild tiny = FixtureBuild.compile(dir.resolve("tiny"), "fixtures/Tiny.java")
                .run("com.example.Tiny", "ranOnce", 1);
        final FixtureBuild alpha = FixtureBuild.compile(dir.resolve("alpha"), "staleness/v1/Alpha.java")
                .run("com.example.Alpha", "go");
        final Path jar = Jars.pack(dir.resolve("lib/alpha.jar"), alpha.classes());

        final ScoringResult result = FixtureBuild.scoreTogether(List.of(tiny.classes(), jar),
                List.of(tiny.exec(), alpha.exec()), THRESHOLD);

        assertEquals(1.0, ScoreRows.row(result, "com.example.Tiny#ranOnce(int)").coverage());
        assertEquals(1.0, ScoreRows.row(result, "com.example.Alpha#go()").coverage());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"META-INF/versions/17/com/example/Tiny.class", "module-info.class",
        "package-info.class"})
    void a_jar_entry_that_is_not_a_class_of_the_jar_is_not_read(String entry) throws Exception {
        final FixtureBuild alpha = FixtureBuild.compile(dir.resolve("alpha"), "staleness/v1/Alpha.java")
                .run("com.example.Alpha", "go");
        final Path old = FixtureBuild.compile(dir.resolve("old"), 17, "fixtures/Tiny.java").classes();
        final Path target = alpha.classes().resolve(entry);
        Files.createDirectories(target.getParent());
        Files.copy(old.resolve("com/example/Tiny.class"), target);
        final Path jar = Jars.pack(dir.resolve("lib/alpha.jar"), alpha.classes());

        final ScoringResult result = FixtureBuild.scoreTogether(List.of(jar), List.of(alpha.exec()), THRESHOLD);

        assertEquals(1.0, ScoreRows.row(result, "com.example.Alpha#go()").coverage());
    }

    @Test
    void a_class_in_a_jar_that_is_refused_is_named_by_the_jar_and_the_entry() throws Exception {
        final Path old = FixtureBuild.compile(dir.resolve("old"), 17, "fixtures/Tiny.java").classes();
        final Path jar = Jars.pack(dir.resolve("lib/old.jar"), old);

        final String message = assertThrows(InvalidInput.class,
                () -> FixtureBuild.scoreTogether(List.of(jar), List.of(), THRESHOLD)).getMessage();

        assertEquals("fast-crap: " + jar + "!/com/example/Tiny.class is compiled for Java 17 (class version 61); "
                + "fast-crap scores Java 21 and newer", message);
    }
}
