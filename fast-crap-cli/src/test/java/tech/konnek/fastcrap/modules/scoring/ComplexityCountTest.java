package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.FixtureBuild;
import tech.konnek.fastcrap.ScoreRows;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.nio.file.Path;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class ComplexityCountTest {

    @TempDir
    static Path dir;

    private static ScoringResult result;

    @BeforeAll
    static void compileAndScoreTheFixtures() throws Exception {
        result = FixtureBuild.compile(dir, "fixtures/Constructs.java", "patterns/StringSwitch.java",
                "patterns/TryWithResources.java", "patterns/AssertCheck.java", "patterns/RecordPattern.java",
                "patterns/FinallyCopies.java", "patterns/ExhaustiveSwitch.java").scoreWithoutCoverage(30.0);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource
    void one_row_per_construct(String label, String method, int expectedComplexity) {
        assertEquals(expectedComplexity, ScoreRows.row(result, "com.example." + method).complexity());
    }

    static Stream<Arguments> one_row_per_construct() {
        return Stream.of(
                arguments("a straight line is 1", "Constructs#straightLine(int)", 1),
                arguments("an if is 2", "Constructs#oneIf(int)", 2),
                arguments("if and else if is 3", "Constructs#ifElseIf(int)", 3),
                arguments("&& is 3", "Constructs#andCondition(boolean, boolean)", 3),
                arguments("|| is 3", "Constructs#orCondition(boolean, boolean)", 3),
                arguments("?: is 2", "Constructs#ternary(int)", 2),
                arguments("for is 2", "Constructs#forLoop(int)", 2),
                arguments("while is 2", "Constructs#whileLoop(int)", 2),
                arguments("do/while is 2", "Constructs#doWhileLoop(int)", 2),
                arguments("try with one catch is 1", "Constructs#tryWithOneCatch(int)", 1),
                arguments("a classic switch with 3 cases and a default is 4",
                        "Constructs#classicSwitchWithDefault(int)", 4),
                arguments("a classic int switch with 3 cases and no default is 4",
                        "Constructs#classicSwitchWithoutDefault(int)", 4),
                arguments("case 1, 2 -> plus case 3 -> plus default is 3",
                        "Constructs#arrowSwitchWithGroupedLabels(int)", 3),
                arguments("a pattern switch with 3 cases is 4",
                        "Constructs#patternSwitch(Object)", 4),
                arguments("a pattern switch with 3 cases, one with a when guard, is 5",
                        "Constructs#patternSwitchWithGuard(Object)", 5),
                arguments("an instanceof pattern is 2", "Constructs#instanceofPattern(Object)", 2),
                arguments("an exhaustive enum switch with 3 cases and no default is 4",
                        "ExhaustiveSwitch#exhaustiveEnumSwitch(ExhaustiveSwitch.Color)", 4),
                arguments("a string switch with 3 cases is 4", "StringSwitch#stringSwitch(String)", 4),
                arguments("try-with-resources with one resource is 1",
                        "TryWithResources#oneResource(StringReader)", 1),
                arguments("try-with-resources with two resources is 1",
                        "TryWithResources#twoResources(StringReader, StringReader)", 1),
                arguments("assert x > 0 is 2", "AssertCheck#assertPositive(int)", 2),
                arguments("the class's static initialiser that sets up the assert flag is 1",
                        "AssertCheck#<clinit>()", 1),
                arguments("a record pattern case Point(int x, int y) with one other case is 3",
                        "RecordPattern#recordPattern(Object)", 3),
                arguments("try { a(); } finally { if (x) b(); } counts the copies of the finally block once, so 2",
                        "FinallyCopies#finallyCopies(boolean)", 2),
                arguments("a lambda with an if has its own row with 2", "Constructs#lambda$lambdaHost$0(int)", 2),
                arguments("the method holding that lambda is 1", "Constructs#lambdaHost()", 1));
    }
}
