package tech.konnek.fastcrap;

import tech.konnek.fastcrap.modules.scoring.*;

import org.jacoco.agent.AgentJar;
import org.jacoco.core.data.ExecutionDataWriter;

import java.io.*;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import javax.tools.*;

/**
 * Compiles fixture sources from the test resources and runs named methods in a child JVM under the JaCoCo
 * agent, which writes the {@code jacoco.exec}. The compiled classes stay as javac wrote them; only the
 * copies the child loads are instrumented. A child JVM, not this one: PIT's JVMs switch JaCoCo's
 * in-process instrumentation off.
 */
public final class FixtureBuild {

    private static final int CURRENT_RELEASE = 21;

    private static final ClassFilter NO_FILTER = new ClassFilter(List.of(), List.of());

    private final Path classDir;

    private static final Path AGENT = extractedAgent();

    private final Path execFile;

    private FixtureBuild(Path classes, Path exec) {
        this.classDir = classes;
        this.execFile = exec;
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
        final Process child = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-javaagent:%s=destfile=%s,excludes=%s".formatted(AGENT, execFile, FixtureRun.class.getName()),
                "-cp", classDir + File.pathSeparator + runnerLocation(),
                FixtureRun.class.getName(), className, methodName)
                .redirectErrorStream(true).start();
        try (ObjectOutputStream stdin = new ObjectOutputStream(child.getOutputStream())) {
            stdin.writeObject(arguments);
        }
        final String output = new String(child.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (child.waitFor() != 0) {
            throw new IllegalStateException(
                    "fixture run of %s.%s failed:%n%s".formatted(className, methodName, output));
        }
        return this;
    }

    private static Path runnerLocation() throws URISyntaxException {
        return Path.of(FixtureRun.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    }

    private static Path extractedAgent() {
        try {
            final Path jar = Files.createTempFile("jacocoagent", ".jar");
            jar.toFile().deleteOnExit();
            AgentJar.extractTo(jar.toFile());
            return jar;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Path classes() {
        return classDir;
    }

    public Path exec() throws IOException {
        if (Files.notExists(execFile)) {
            try (OutputStream out = Files.newOutputStream(execFile)) {
                new ExecutionDataWriter(out).flush();
            }
        }
        return execFile;
    }

    public ScoringResult score(double threshold) throws IOException, InvalidInput {
        return score(threshold, CoverageKind.INSTRUCTION);
    }

    public ScoringResult score(double threshold, CoverageKind kind) throws IOException, InvalidInput {
        return scoreTogether(List.of(classDir), List.of(exec()), threshold, kind, NO_FILTER);
    }

    public ScoringResult scoreWithoutCoverage(double threshold) throws InvalidInput {
        return scoreWithoutCoverage(threshold, NO_FILTER);
    }

    public ScoringResult scoreWithoutCoverage(double threshold, ClassFilter filter) throws InvalidInput {
        return scoreTogether(List.of(classDir), List.of(), threshold, filter);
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
}
