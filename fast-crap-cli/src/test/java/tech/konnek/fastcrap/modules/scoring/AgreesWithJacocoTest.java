package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;

import org.jacoco.core.analysis.Analyzer;
import org.jacoco.core.data.ExecutionDataStore;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class AgreesWithJacocoTest {

    private record Key(String className, String methodName, String descriptor) {
    }

    @TempDir
    Path dir;

    @Test
    void every_method_without_a_javac_pattern_has_the_complexity_jacoco_counts() throws Exception {
        final FixtureBuild build = FixtureBuild.compile(dir, "fixtures/Constructs.java", "fixtures/Crapped.java",
                "fixtures/Ranked.java");
        final Map<Key, Integer> jacoco = jacocoComplexities(build.classes());
        final Map<Key, Integer> ours = build.scoreWithoutCoverage(30.0).scores().stream()
                .filter(score -> jacoco.containsKey(keyOf(score)))
                .collect(Collectors.toMap(AgreesWithJacocoTest::keyOf, MethodScore::complexity, (first, last) -> last));

        assertFalse(jacoco.isEmpty(), "JaCoCo lists methods");
        assertEquals(jacoco, ours);
    }

    private static Key keyOf(MethodScore score) {
        return new Key(score.id().className(), score.id().methodName(), score.id().descriptor());
    }

    private static Map<Key, Integer> jacocoComplexities(Path classes) throws IOException {
        final Map<Key, Integer> complexities = new HashMap<>();
        new Analyzer(new ExecutionDataStore(), coverage -> coverage.getMethods().forEach(method ->
                complexities.put(new Key(coverage.getName().replace('/', '.'), method.getName(), method.getDesc()),
                        method.getComplexityCounter().getTotalCount()))).analyzeAll(classes.toFile());
        return complexities;
    }
}
