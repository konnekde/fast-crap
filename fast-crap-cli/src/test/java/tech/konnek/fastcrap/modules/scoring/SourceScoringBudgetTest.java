package tech.konnek.fastcrap.modules.scoring;

import tech.konnek.fastcrap.*;
import tech.konnek.fastcrap.modules.scoring.internal.*;
import tech.konnek.fastcrap.modules.scoring.internal.typescript.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.stream.*;

import static org.junit.jupiter.api.Assertions.*;

/** A parse that runs over its budget or never finishes: the file is one not-parsed row and the run goes on. */
class SourceScoringBudgetTest {

    @Test
    void a_parse_over_the_budget_is_one_not_parsed_row(@TempDir Path dir) throws Exception {
        final String path = dir.toAbsolutePath() + "/src/big.js";
        final String source = IntStream.range(0, 20_000).mapToObj(i -> "function f" + i + "() { return " + i + "; }\n")
                .collect(Collectors.joining());
        final IstanbulProject project = IstanbulProject.at(dir).file("src/big.js", source)
                .istanbul(IstanbulProject.stmt(1, 17, 1), IstanbulProject.call(1, 9, 1));

        final ScoringResult result = project.scoreReportsWithin(Duration.ZERO, 5.0, project.writeReport());

        assertEquals(List.of(path + " (not parsed)"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of("fast-crap: cannot parse " + path + ":1:1 (took longer than 0 s); scored as 10 x the "
                + "threshold -- exclude it with --exclude"), result.warnings());
    }

    @Test
    @Timeout(30)
    void a_parse_over_the_budget_is_stopped(@TempDir Path dir) throws Exception {
        IstanbulProject.at(dir.resolve("warm")).file("src/one.js", IstanbulProject.THIN_SOURCE)
                .istanbul(IstanbulProject.THIN_COVERAGE).score(30.0);
        final String source = IntStream.range(0, 20_000).mapToObj(i -> "function f" + i + "() { return " + i + "; }\n")
                .collect(Collectors.joining());
        final IstanbulProject project = IstanbulProject.at(dir).file("src/big.js", source)
                .istanbul(IstanbulProject.stmt(1, 17, 1), IstanbulProject.call(1, 9, 1));
        final Set<Thread> before = parserThreads();

        project.scoreReportsWithin(Duration.ofMillis(200), 5.0, project.writeReport());

        assertNoParserStillRunningSince(before, PARSER_STOPS_WITHIN);
    }

    private static final Duration PARSER_STOPS_WITHIN = Duration.ofSeconds(3);

    private static final int PREDICTION_DEPTH = 10;

    private static final int LINES_THE_LEXER_NEEDS_SECONDS_FOR = 550_000;

    @Test
    @Timeout(30)
    void the_budget_stops_the_parse_phase(@TempDir Path dir) throws Exception {
        final String path = dir.toAbsolutePath() + "/src/big.ts";
        final String source = "const x = a\n[b] = function () {\n"
                + "subscribe({ next: (v) => {\n".repeat(PREDICTION_DEPTH) + "x();\n"
                + "} });\n".repeat(PREDICTION_DEPTH) + "};\n";
        final IstanbulProject project = IstanbulProject.at(dir).file("src/big.ts", source)
                .istanbul(IstanbulProject.stmt(1, 17, 1), IstanbulProject.call(1, 9, 1));
        final Set<Thread> before = parserThreads();

        final ScoringResult result = project.scoreReportsWithin(Duration.ofMillis(200), 5.0, project.writeReport());

        assertEquals(List.of(path + " (not parsed)"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of("fast-crap: cannot parse " + path + ":1:1 (took longer than 0 s); scored as 10 x the "
                + "threshold -- exclude it with --exclude"), result.warnings());
        assertNoParserStillRunningSince(before, PARSER_STOPS_WITHIN);
    }

    @Test
    @Timeout(30)
    void the_budget_stops_lexing(@TempDir Path dir) throws Exception {
        final String path = dir.toAbsolutePath() + "/src/big.ts";
        final IstanbulProject project = IstanbulProject.at(dir)
                .file("src/big.ts", "a / b / c;\n".repeat(LINES_THE_LEXER_NEEDS_SECONDS_FOR))
                .istanbul(IstanbulProject.stmt(1, 17, 1));
        final Set<Thread> before = parserThreads();

        final ScoringResult result = project.scoreReportsWithin(Duration.ofMillis(50), 5.0, project.writeReport());

        assertEquals(List.of(path + " (not parsed)"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(List.of("fast-crap: cannot parse " + path + ":1:1 (took longer than 0 s); scored as 10 x the "
                + "threshold -- exclude it with --exclude"), result.warnings());
        assertNoParserStillRunningSince(before, Duration.ofMillis(500));
    }

    private static void assertNoParserStillRunningSince(Set<Thread> before, Duration within)
            throws InterruptedException {
        final Set<Thread> started = parserThreads();
        started.removeAll(before);
        for (Thread parser : started) {
            parser.join(within.toMillis());
            assertFalse(parser.isAlive());
        }
    }

    static final class InMemoryFunctionLister implements FunctionLister {

        private final FunctionLister typescript = new TypeScriptFunctions(Duration.ofSeconds(10));

        private final String misbehavingFile;

        private final Misbehaviour misbehaviour;

        InMemoryFunctionLister(String misbehavingFile, Misbehaviour misbehaviour) {
            this.misbehavingFile = misbehavingFile;
            this.misbehaviour = misbehaviour;
        }

        @FunctionalInterface
        interface Misbehaviour {

            List<SourceFunction> listing(String path, String text) throws UnparseableSource;
        }

        @Override
        public boolean reads(String path) {
            return typescript.reads(path);
        }

        @Override
        public boolean generated(String path, String text) throws UnparseableSource {
            return typescript.generated(path, text);
        }

        @Override
        public List<SourceFunction> functions(String path, String text) throws UnparseableSource, SkippedSource {
            return path.endsWith(misbehavingFile) ? misbehaviour.listing(path, text) : typescript.functions(path, text);
        }
    }

    private static IstanbulProject typescriptFilesNamed(Path dir, String file) throws Exception {
        return IstanbulProject.at(dir)
                .file(file, IstanbulProject.THIN_TYPESCRIPT_SOURCE).istanbul(IstanbulProject.THIN_TYPESCRIPT_COVERAGE)
                .file("src/one.ts", IstanbulProject.THIN_TYPESCRIPT_SOURCE)
                .istanbul(IstanbulProject.THIN_TYPESCRIPT_COVERAGE);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("misbehaviours")
    @Timeout(30)
    void a_file_the_lister_cannot_finish_is_one_not_parsed_row_and_the_other_files_are_scored(String label,
            InMemoryFunctionLister.Misbehaviour misbehaviour, String reason, @TempDir Path dir) throws Exception {
        final String bad = dir.toAbsolutePath() + "/src/bad.ts";
        final IstanbulProject project = typescriptFilesNamed(dir, "src/bad.ts");

        final ScoringResult result = project.scoreReportsThrough(new InMemoryFunctionLister("src/bad.ts",
                misbehaviour), 5.0, project.writeReport());

        assertEquals(List.of(bad + " (not parsed)", dir.toAbsolutePath() + "/src/one.ts#one"),
                result.scores().stream().map(score -> score.id().displayName()).toList());
        assertEquals(1.0, ScoreRows.row(result, dir.toAbsolutePath() + "/src/one.ts#one").coverage());
        assertEquals(List.of("fast-crap: cannot parse " + bad + ":1:1 (" + reason + "); scored as 10 x the "
                + "threshold -- exclude it with --exclude"), result.warnings());
    }

    static Stream<Arguments> misbehaviours() {
        final Parsing<TypeScriptParser> blocked = new Parsing<>(TypeScriptLexer::new, TypeScriptParser::new,
                TypeScriptParser::program, token -> 0, Duration.ofMillis(100));
        return Stream.of(
                Arguments.of("a lister that crashes", (InMemoryFunctionLister.Misbehaviour) (path, text) -> {
                    throw new IllegalStateException("boom");
                }, "internal error: java.lang.IllegalStateException: boom"),
                Arguments.of("a lister that blocks past the budget",
                        (InMemoryFunctionLister.Misbehaviour) (path, text) ->
                                blocked.run(path, text, tree -> neverFinishes()),
                        "took longer than 0 s"));
    }

    private static List<SourceFunction> neverFinishes() {
        try {
            new CountDownLatch(1).await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return List.of();
    }

    private static Set<Thread> parserThreads() {
        return Thread.getAllStackTraces().keySet().stream().filter(thread -> "source-parser".equals(thread.getName()))
                .collect(Collectors.toSet());
    }
}
