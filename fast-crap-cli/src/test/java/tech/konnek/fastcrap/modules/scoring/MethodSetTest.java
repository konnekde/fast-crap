package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MethodSetTest {

    @TempDir
    static Path dir;

    private static ScoringResult result;

    private static Set<String> displayNames;

    @BeforeAll
    static void compileAndScoreTheFixtures() throws Exception {
        result = FixtureBuild.compile(dir.resolve("kinds"), "fixtures/Shape.java", "fixtures/Mode.java",
                "fixtures/SwitchOnMode.java").scoreWithoutCoverage(30.0);
        displayNames = FixtureBuild.compile(dir.resolve("names"), "fixtures/Signatures.java", "fixtures/Cart.java",
                        "fixtures/Order.java", "fixtures/Item.java", "patterns/AssertCheck.java")
                .scoreWithoutCoverage(30.0).scores().stream().map(score -> score.id().displayName())
                .collect(Collectors.toSet());
    }

    private static ScoringResult loaded;

    private static ScoringResult notLoaded;

    @BeforeAll
    static void scoreMethodsJacocoDoesNotMeasure() throws Exception {
        final String[] sources = {"fixtures/Mode.java", "fixtures/Money.java", "fixtures/Tiny.java",
            "fixtures/PublicCtor.java", "fixtures/Ranked.java"};
        loaded = FixtureBuild.compile(dir.resolve("loaded"), sources)
                .run("com.example.Mode", "values").run("com.example.Money", "zero")
                .run("com.example.Tiny", "ranOnce", 1).run("com.example.PublicCtor", "touch")
                .score(30.0);
        notLoaded = FixtureBuild.compile(dir.resolve("not-loaded"), sources)
                .run("com.example.Ranked", "low").score(30.0);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "enum valueOf in a loaded class|com.example.Mode#valueOf(String)|1.0",
        "a record's equals in a loaded class|com.example.Money#equals(Object)|1.0",
        "an empty private constructor in a loaded class|com.example.Tiny#<init>()|1.0",
        "a public empty constructor never run in a loaded class|com.example.PublicCtor#<init>()|0.0"})
    void methods_jacoco_does_not_measure_count_as_covered_when_their_class_was_loaded(String label,
            String displayName, double expectedCoverage) {
        assertEquals(expectedCoverage, ScoreRows.row(loaded, displayName).coverage());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "enum valueOf in a class never loaded|com.example.Mode#valueOf(String)",
        "a record's equals in a class never loaded|com.example.Money#equals(Object)",
        "an empty private constructor in a class never loaded|com.example.Tiny#<init>()"})
    void methods_jacoco_does_not_measure_count_as_uncovered_when_their_class_was_never_loaded(String label,
            String displayName) {
        assertEquals(0.0, ScoreRows.row(notLoaded, displayName).coverage());
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {
        "com.example.Signatures#price(Cart, int)",
        "com.example.Signatures#noArguments()",
        "com.example.Signatures#arrayArgument(String[])",
        "com.example.Signatures#primitiveArguments(long, boolean)",
        "com.example.Signatures#nestedArgument(Signatures.Line)",
        "com.example.AssertCheck#<clinit>()",
        "com.example.Order#<init>()",
        "com.example.Order#price(List)",
        "com.example.Order#lambda$price$0(Item)"})
    void a_method_reads_as_in_source_in_its_display_name(String expectedDisplayName) {
        assertTrue(displayNames.contains(expectedDisplayName), displayNames.toString());
    }

    private static Set<String> scoredMethodsOf(String className) {
        return result.scores().stream().map(MethodScore::id)
                .filter(id -> id.className().equals(className))
                .map(id -> id.methodName() + id.descriptor())
                .collect(Collectors.toSet());
    }

    @Test
    void a_bridge_an_abstract_and_a_native_method_are_not_scored() {
        assertEquals(Set.of("<init>()V", "compareTo(Lcom/example/Shape;)I"), scoredMethodsOf("com.example.Shape"));
    }

    @Test
    void an_enums_synthetic_values_helper_is_not_scored() {
        assertEquals(Set.of("<init>(Ljava/lang/String;I)V", "values()[Lcom/example/Mode;",
                "valueOf(Ljava/lang/String;)Lcom/example/Mode;", "<clinit>()V"), scoredMethodsOf("com.example.Mode"));
    }

    @Test
    void the_synthetic_class_javac_writes_for_a_switch_on_another_classes_enum_is_not_scored() {
        assertEquals(Set.of(), scoredMethodsOf("com.example.SwitchOnMode$1"));
    }

    @Test
    void classes_and_methods_annotated_with_a_generated_annotation_are_not_scored(@TempDir Path generatedDir)
            throws Exception {
        final ScoringResult generated = FixtureBuild.compile(generatedDir, "fixtures/Generated.java",
                "fixtures/MyGeneratedCode.java", "fixtures/GeneratedByTool.java", "fixtures/GeneratedByOther.java",
                "fixtures/PartlyGenerated.java", "fixtures/Plain.java", "fixtures/InGeneratedPackage.java")
                .scoreWithoutCoverage(30.0);

        assertEquals(Set.of("com.example.PartlyGenerated", "a.generated.InGeneratedPackage"),
                generated.scores().stream().map(score -> score.id().className()).collect(Collectors.toSet()));
        assertEquals(Set.of("com.example.PartlyGenerated#<init>()", "com.example.PartlyGenerated#handWritten()",
                "a.generated.InGeneratedPackage#<init>()", "a.generated.InGeneratedPackage#work()"),
                generated.scores().stream().map(score -> score.id().displayName()).collect(Collectors.toSet()));
    }
}
