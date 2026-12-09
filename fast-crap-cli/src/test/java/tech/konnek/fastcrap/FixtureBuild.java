package tech.konnek.fastcrap;

import tech.konnek.fastcrap.modules.scoring.ClassFilter;
import tech.konnek.fastcrap.modules.scoring.CoverageKind;
import tech.konnek.fastcrap.modules.scoring.InvalidInput;
import tech.konnek.fastcrap.modules.scoring.ScoringFactory;
import tech.konnek.fastcrap.modules.scoring.ScoringRequest;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import org.jacoco.core.data.ExecutionDataWriter;
import org.jacoco.core.instr.Instrumenter;
import org.jacoco.core.runtime.LoggerRuntime;
import org.jacoco.core.runtime.RuntimeData;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/**
 * Compiles fixture sources from the test resources, runs named methods under JaCoCo's runtime and writes
 * the resulting {@code jacoco.exec}. The compiled classes stay as javac wrote them; only the copies loaded
 * to run are instrumented.
 */
public final class FixtureBuild {

    private static final int CURRENT_RELEASE = 21;

    private static final ClassFilter NO_FILTER = new ClassFilter(List.of(), List.of());

    private final Path classes;

    private final Path exec;

    private final RuntimeData data = new RuntimeData();

    private final InstrumentingLoader loader;

    private FixtureBuild(Path classes, Path exec) throws Exception {
        this.classes = classes;
        this.exec = exec;
        final LoggerRuntime runtime = new LoggerRuntime();
        runtime.startup(data);
        this.loader = new InstrumentingLoader(classes, new Instrumenter(runtime));
    }

    public static FixtureBuild compile(Path dir, String... sources) throws Exception {
        return compile(dir, CURRENT_RELEASE, sources);
    }

    public static FixtureBuild compile(Path dir, int release, String... sources) throws Exception {
        return compile(dir, release, List.of(), copied(dir, sources));
    }

    /** Compiles with {@code -g:none}: the class files carry no line numbers. */
    public static FixtureBuild compileWithoutLineNumbers(Path dir, String... sources) throws Exception {
        return compile(dir, CURRENT_RELEASE, List.of("-g:none"), copied(dir, sources));
    }

    private static List<Path> copied(Path dir, String... sources) throws IOException {
        final Path src = Files.createDirectories(dir.resolve("src"));
        final List<Path> files = new ArrayList<>();
        for (final String source : sources) {
            files.add(copyResource(source, src));
        }
        return files;
    }

    /** Compiles one tiny class with the given binary name, e.g. {@code com.example.Order$Line}. */
    public static FixtureBuild compileClassNamed(Path dir, String binaryName) throws Exception {
        final Path src = Files.createDirectories(dir.resolve("src"));
        final String outer = binaryName.substring(binaryName.lastIndexOf('.') + 1).split("\\$")[0];
        final Path file = Files.writeString(src.resolve(outer + ".java"), sourceOf(binaryName));
        return compile(dir, CURRENT_RELEASE, List.of(), List.of(file));
    }

    private static String sourceOf(String binaryName) {
        final int lastDot = binaryName.lastIndexOf('.');
        final String packageLine = lastDot < 0 ? "" : "package " + binaryName.substring(0, lastDot) + ";\n";
        final String[] outerAndNested = binaryName.substring(lastDot + 1).split("\\$");
        return outerAndNested.length == 1
                ? packageLine + "public class " + outerAndNested[0] + " { public static int m() { return 1; } }"
                : packageLine + "public interface " + outerAndNested[0] + " { final class " + outerAndNested[1]
                        + " { public static int m() { return 1; } } }";
    }

    private static FixtureBuild compile(Path dir, int release, List<String> options, List<Path> files)
            throws Exception {
        final Path classes = Files.createDirectories(dir.resolve("classes"));
        final JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        try (StandardJavaFileManager manager = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            final boolean compiled = compiler.getTask(null, manager, null,
                    Stream.concat(Stream.of("--release", String.valueOf(release), "-d", classes.toString()),
                            options.stream()).toList(), null,
                    manager.getJavaFileObjectsFromPaths(files)).call();
            if (!compiled) {
                throw new IllegalStateException("fixture does not compile: " + files);
            }
        }
        return new FixtureBuild(classes, dir.resolve("jacoco.exec"));
    }

    public FixtureBuild run(String className, String methodName, Object... arguments) throws Exception {
        final Method method = Arrays.stream(loader.loadClass(className).getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(methodName))
                .findFirst().orElseThrow();
        method.invoke(null, arguments);
        return this;
    }

    public Path classes() {
        return classes;
    }

    public Path exec() throws IOException {
        try (OutputStream out = Files.newOutputStream(exec)) {
            final ExecutionDataWriter writer = new ExecutionDataWriter(out);
            data.collect(writer, writer, false);
        }
        return exec;
    }

    public ScoringResult score(double threshold) throws IOException, InvalidInput {
        return score(threshold, CoverageKind.INSTRUCTION);
    }

    public ScoringResult score(double threshold, CoverageKind kind) throws IOException, InvalidInput {
        return scoreTogether(List.of(classes), List.of(exec()), threshold, kind, NO_FILTER);
    }

    public ScoringResult scoreWithoutCoverage(double threshold) throws InvalidInput {
        return scoreWithoutCoverage(threshold, NO_FILTER);
    }

    public ScoringResult scoreWithoutCoverage(double threshold, ClassFilter filter) throws InvalidInput {
        return scoreTogether(List.of(classes), List.of(), threshold, filter);
    }

    public static ScoringResult scoreTogether(List<Path> classLocations, List<Path> execFiles, double threshold)
            throws InvalidInput {
        return scoreTogether(classLocations, execFiles, threshold, new ClassFilter(List.of(), List.of()));
    }

    public static ScoringResult scoreTogether(List<Path> classLocations, List<Path> execFiles, double threshold,
                                              ClassFilter filter) throws InvalidInput {
        return scoreTogether(classLocations, execFiles, threshold, CoverageKind.INSTRUCTION, filter);
    }

    private static ScoringResult scoreTogether(List<Path> classLocations, List<Path> execFiles, double threshold,
                                               CoverageKind kind, ClassFilter filter) throws InvalidInput {
        return ScoringFactory.scoring().score(new ScoringRequest(classLocations, execFiles, threshold, kind, filter));
    }

    private static Path copyResource(String resource, Path src) throws IOException {
        try (InputStream in = FixtureBuild.class.getResourceAsStream("/" + resource)) {
            final Path target = src.resolve(Path.of(resource).getFileName().toString());
            Files.write(target, in.readAllBytes());
            return target;
        }
    }

    private static final class InstrumentingLoader extends ClassLoader {

        private final Path root;

        private final Instrumenter instrumenter;

        InstrumentingLoader(Path root, Instrumenter instrumenter) {
            super(FixtureBuild.class.getClassLoader());
            this.root = root;
            this.instrumenter = instrumenter;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            try {
                final byte[] original = Files.readAllBytes(root.resolve(name.replace('.', '/') + ".class"));
                final byte[] instrumented = instrumenter.instrument(original, name);
                return defineClass(name, instrumented, 0, instrumented.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }
}
