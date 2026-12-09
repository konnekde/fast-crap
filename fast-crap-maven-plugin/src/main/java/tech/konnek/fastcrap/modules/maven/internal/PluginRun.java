package tech.konnek.fastcrap.modules.maven.internal;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.reports.ReportNotWritten;
import tech.konnek.fastcrap.modules.reports.Reports;
import tech.konnek.fastcrap.modules.reports.RunMode;
import tech.konnek.fastcrap.modules.scoring.ClassFilter;
import tech.konnek.fastcrap.modules.scoring.CoverageKind;
import tech.konnek.fastcrap.modules.scoring.CrapScoring;
import tech.konnek.fastcrap.modules.scoring.InvalidInput;
import tech.konnek.fastcrap.modules.scoring.ScoringRequest;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.logging.Log;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class PluginRun {

    private static final String DEVELOPMENT_VERSION = "dev";

    // ".0" at the end of "30.0"
    private static final Pattern WHOLE_NUMBER_FRACTION = Pattern.compile("\\.0$");

    private static final String NO_COVERAGE_FILE = "fast-crap: no coverage file at ";

    private static final String MODULE_SKIPPED = "; module skipped";

    private PluginRun() {
    }

    static boolean hasClassesToScore(PluginSettings settings) throws MojoExecutionException {
        return !isPom(settings) && !noClassesToScore(settings, classLocations(settings));
    }

    static Optional<ScoringResult> score(PluginSettings settings, CrapScoring scoring, Log log)
            throws MojoExecutionException {
        if (isPom(settings)) {
            return Optional.empty();
        }
        final MissingCoverage missing = validated(settings);
        final CoverageKind coverage = coverage(settings.coverage());
        final List<Path> classLocations = classLocations(settings);
        if (noClassesToScore(settings, classLocations)) {
            log.info("fast-crap: no classes in " + shown(settings, classLocations) + MODULE_SKIPPED);
            return Optional.empty();
        }
        final List<Path> declared = execFiles(settings);
        final List<Path> execFiles = declared.stream().filter(Files::exists).toList();
        refuseWhenSomeAreAbsent(settings, declared, execFiles);
        if (execFiles.isEmpty() && missing == MissingCoverage.SKIP) {
            log.warn(NO_COVERAGE_FILE + shown(settings, declared) + MODULE_SKIPPED);
            return Optional.empty();
        }
        return Optional.of(score(settings, scoring, new ScoringRequest(classLocations, execFiles,
                settings.threshold(), coverage, new ClassFilter(settings.includes(), settings.excludes()))));
    }

    private static boolean isPom(PluginSettings settings) {
        return "pom".equals(settings.project().getPackaging());
    }

    private static CoverageKind coverage(String value) throws MojoExecutionException {
        try {
            return CoverageKind.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new MojoExecutionException(
                    "fast-crap: coverage must be instruction, line or branch, got '" + value + "'", e);
        }
    }

    private static MissingCoverage validated(PluginSettings settings) throws MojoExecutionException {
        if (!(settings.threshold() > 0)) {
            throw new MojoExecutionException("fast-crap: threshold must be a number above 0, got '"
                    + WHOLE_NUMBER_FRACTION.matcher(settings.threshold().toString()).replaceFirst("") + "'");
        }
        return MissingCoverage.parse(settings.missingCoverage());
    }

    private static ScoringResult score(PluginSettings settings, CrapScoring scoring, ScoringRequest request)
            throws MojoExecutionException {
        try {
            return scoring.score(request);
        } catch (InvalidInput e) {
            throw new MojoExecutionException(relativized(settings, e.getMessage()), e);
        }
    }

    static String version() {
        final String implemented = PluginRun.class.getPackage().getImplementationVersion();
        return implemented == null ? DEVELOPMENT_VERSION : implemented;
    }

    static List<String> publish(PluginSettings settings, Reports reports, ScoringResult result, RunMode mode,
                                Log log) throws MojoExecutionException {
        final List<String> lines = reports.consoleLines(result, shownFiles(settings), mode);
        lines.forEach(log::info);
        try {
            reports.write(result, files(settings));
        } catch (ReportNotWritten e) {
            throw new MojoExecutionException(relativized(settings, e.getMessage()));
        }
        return lines;
    }

    static ReportFiles files(PluginSettings settings) {
        return new ReportFiles(settings.project().getArtifactId(), classLocations(settings),
                Optional.of(settings.htmlReport().toPath()),
                Optional.ofNullable(settings.jsonReport()).map(File::toPath),
                Optional.ofNullable(settings.xmlReport()).map(File::toPath));
    }

    static ReportFiles shownFiles(PluginSettings settings) {
        return new ReportFiles(settings.project().getArtifactId(), List.of(),
                Optional.of(settings.project().getBasedir().toPath().relativize(settings.htmlReport().toPath())),
                Optional.empty(), Optional.empty());
    }

    static String relativized(PluginSettings settings, String message) {
        return message.replace(settings.project().getBasedir() + File.separator, "");
    }

    private static void refuseWhenSomeAreAbsent(PluginSettings settings, List<Path> declared,
                                                List<Path> present) throws MojoExecutionException {
        if (!present.isEmpty() && present.size() < declared.size()) {
            final Path absent = declared.stream().filter(Files::notExists).findFirst().orElseThrow();
            throw new MojoExecutionException(NO_COVERAGE_FILE + shown(settings, List.of(absent)));
        }
    }

    private static List<Path> classLocations(PluginSettings settings) {
        if (settings.classesDirectories().isEmpty()) {
            return List.of(Path.of(settings.project().getBuild().getOutputDirectory()));
        }
        return settings.classesDirectories().stream().map(File::toPath).toList();
    }

    private static boolean noClassesToScore(PluginSettings settings, List<Path> locations)
            throws MojoExecutionException {
        final boolean configuredButAbsent = !settings.classesDirectories().isEmpty()
                && locations.stream().anyMatch(Files::notExists);
        return !configuredButAbsent && !holdsAClass(locations);
    }

    private static boolean holdsAClass(List<Path> locations) throws MojoExecutionException {
        for (final Path location : locations) {
            if (Files.isRegularFile(location) || Files.isDirectory(location) && holdsAClass(location)) {
                return true;
            }
        }
        return false;
    }

    private static boolean holdsAClass(Path directory) throws MojoExecutionException {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.anyMatch(file -> file.toString().endsWith(".class"));
        } catch (IOException e) {
            throw new MojoExecutionException("fast-crap: cannot read " + directory + " (" + e.getMessage() + ")", e);
        }
    }

    private static List<Path> execFiles(PluginSettings settings) {
        if (settings.execFiles().isEmpty()) {
            return List.of(Path.of(settings.project().getBuild().getDirectory(), "jacoco.exec"));
        }
        return settings.execFiles().stream().map(File::toPath).toList();
    }

    private static String shown(PluginSettings settings, List<Path> paths) {
        final Path base = settings.project().getBasedir().toPath();
        return paths.stream().map(path -> base.relativize(path).toString()).collect(Collectors.joining(", "));
    }
}
