package tech.konnek.fastcrap.modules.maven.internal;

import org.apache.maven.project.MavenProject;

import java.io.File;
import java.nio.file.Path;
import java.util.*;

/** The settings of one plugin execution in a module at {@code base}: what Maven would hand the mojo. */
final class Execution {

    private final Path base;

    private final MavenProject project = new MavenProject();

    private Double thresholdParameter = 30.0;

    private String coverageParameter = "instruction";

    private String missingCoverageParameter = "uncovered";

    private List<File> classesDirectories = List.of();

    private List<File> execFiles = List.of();

    private List<File> coverageReports = List.of();

    private List<File> sources = List.of();

    private List<String> includes = List.of();

    private List<String> excludes = List.of();

    private Execution(Path base) {
        this.base = base;
        project.setFile(base.resolve("pom.xml").toFile());
        project.setArtifactId("module");
        project.getBuild().setDirectory(base.resolve("target").toString());
        project.getBuild().setOutputDirectory(base.resolve("target/classes").toString());
    }

    static Execution at(Path base) {
        return new Execution(base);
    }

    /** Sets a list parameter by its name; a null entry is what Maven passes for an empty element. */
    Execution given(String parameter, String... entries) {
        switch (parameter) {
            case "classesDirectories" -> classesDirectories = files(entries);
            case "execFiles" -> execFiles = files(entries);
            case "coverageReports" -> coverageReports = files(entries);
            case "sources" -> sources = files(entries);
            case "includes" -> includes = Arrays.asList(entries);
            case "excludes" -> excludes = Arrays.asList(entries);
            default -> throw new IllegalArgumentException(parameter);
        }
        return this;
    }

    Execution threshold(Double value) {
        thresholdParameter = value;
        return this;
    }

    Execution coverage(String kind) {
        coverageParameter = kind;
        return this;
    }

    Execution missingCoverage(String mode) {
        missingCoverageParameter = mode;
        return this;
    }

    Execution packaging(String packaging) {
        project.setPackaging(packaging);
        return this;
    }

    PluginSettings settings() {
        return new PluginSettings(project, thresholdParameter, classesDirectories, execFiles, coverageReports, sources,
                missingCoverageParameter, coverageParameter,
                base.resolve("target/reports/fast-crap/index.html").toFile(), null, null, includes, excludes);
    }

    private List<File> files(String... paths) {
        return Arrays.stream(paths).map(path -> path == null ? null : base.resolve(path).toFile()).toList();
    }
}
