package tech.konnek.fastcrap.modules.maven.internal;

import tech.konnek.fastcrap.modules.reports.*;
import tech.konnek.fastcrap.modules.scoring.*;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.logging.Log;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.*;

final class PluginRun {

    private static final String DEVELOPMENT_VERSION = "dev";

    // ".0" at the end of "30.0"
    private static final Pattern WHOLE_NUMBER_FRACTION = Pattern.compile("\\.0$");

    private static final String NO_COVERAGE_FILE = "fast-crap: no coverage file at ";

    private static final String MODULE_SKIPPED = "; module skipped";

    private static final String NO_COVERAGE_REPORT = "fast-crap: no coverage report at ";

    private static final String EXECUTION_SKIPPED = "; execution skipped";

    private static final String SOURCES = "sources";

    private static final String EXCLUDES = "excludes";

    private PluginRun() {
    }

    private interface Scoring {

        ScoringResult score() throws InvalidInput;
    }

    static boolean hasClassesToScore(PluginSettings settings) throws MojoExecutionException {
        refuseEmptyClassEntries(settings);
        return !settings.coverageReports().isEmpty()
                || !isPom(settings) && !noClassesToScore(settings, classLocations(settings));
    }

    static Optional<ScoringResult> score(PluginSettings settings, CrapScoring scoring, SourceScoring sourceScoring,
                                         Log log) throws MojoExecutionException {
        if (settings.coverageReports().isEmpty()) {
            return scoreClasses(settings, scoring, log);
        }
        return scoreReports(settings, sourceScoring, log);
    }

    private static Optional<ScoringResult> scoreReports(PluginSettings settings, SourceScoring scoring, Log log)
            throws MojoExecutionException {
        final MissingCoverage missing = validated(settings);
        final CoverageKind coverage = coverage(settings.coverage());
        refuseClassesWithReports(settings);
        refuseSourcesThatAreNotDirectories(settings);
        final List<Path> reports = paths(settings.coverageReports());
        final List<Path> absent = reports.stream().filter(Files::notExists).toList();
        if (absent.size() == reports.size() && missing == MissingCoverage.SKIP) {
            log.warn(NO_COVERAGE_REPORT + shown(settings, absent) + EXECUTION_SKIPPED);
            return Optional.empty();
        }
        refuseAbsentReports(settings, absent);
        final SourceScoringRequest request = new SourceScoringRequest(reports, paths(settings.sources()),
                settings.threshold(), coverage, new ClassFilter(settings.includes(), settings.excludes()),
                settings.project().getBasedir().toPath());
        return Optional.of(scored(settings, log, () -> scoring.score(request)));
    }

    private static void refuseAbsentReports(PluginSettings settings, List<Path> absent)
            throws MojoExecutionException {
        if (!absent.isEmpty()) {
            throw new MojoExecutionException("fast-crap: coverage report %s does not exist".formatted(
                    shown(settings, absent.subList(0, 1))));
        }
    }

    private static void refuseClassesWithReports(PluginSettings settings) throws MojoExecutionException {
        if (!settings.classesDirectories().isEmpty() || !settings.execFiles().isEmpty()) {
            throw new MojoExecutionException("fast-crap: give either classesDirectories/execFiles or coverageReports "
                    + "in one execution; add one execution per target, each with its own threshold");
        }
    }

    private static void refuseSourcesThatAreNotDirectories(PluginSettings settings) throws MojoExecutionException {
        for (final Path source : paths(settings.sources())) {
            if (!Files.isDirectory(source)) {
                throw new MojoExecutionException("fast-crap: sources %s is not a directory".formatted(
                        shown(settings, List.of(source))));
            }
        }
    }

    private static void refuseSourcesWithoutReports(PluginSettings settings) throws MojoExecutionException {
        if (!settings.sources().isEmpty()) {
            throw new MojoExecutionException("fast-crap: sources goes with coverageReports");
        }
    }

    private static List<Path> paths(List<File> files) {
        return files.stream().map(File::toPath).toList();
    }

    private static Optional<ScoringResult> scoreClasses(PluginSettings settings, CrapScoring scoring, Log log)
            throws MojoExecutionException {
        if (isPom(settings)) {
            return Optional.empty();
        }
        final MissingCoverage missing = validated(settings);
        final CoverageKind coverage = coverage(settings.coverage());
        refuseSourcesWithoutReports(settings);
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
        final ScoringRequest request = new ScoringRequest(classLocations, execFiles, settings.threshold(), coverage,
                new ClassFilter(settings.includes(), settings.excludes()));
        return Optional.of(scored(settings, log, () -> scoring.score(request)));
    }

    private static boolean isPom(PluginSettings settings) {
        return "pom".equals(settings.project().getPackaging());
    }

    private static CoverageKind coverage(String value) throws MojoExecutionException {
        final String name = value.toUpperCase(Locale.ROOT);
        return Arrays.stream(CoverageKind.values()).filter(known -> known.name().equals(name)).findFirst()
                .orElseThrow(() -> new MojoExecutionException(
                        "fast-crap: coverage must be instruction, line or branch, got '" + value + "'"));
    }

    private static MissingCoverage validated(PluginSettings settings) throws MojoExecutionException {
        if (!(settings.threshold() > 0)) {
            throw new MojoExecutionException("fast-crap: threshold must be a number above 0, got '"
                    + WHOLE_NUMBER_FRACTION.matcher(settings.threshold().toString()).replaceFirst("") + "'");
        }
        refuseEmptyEntry("includes", settings.includes());
        refuseEmptyEntry(EXCLUDES, settings.excludes());
        refuseEmptyEntry(SOURCES, settings.sources());
        refuseEmptyEntry("coverageReports", settings.coverageReports());
        refuseEmptyClassEntries(settings);
        return MissingCoverage.parse(settings.missingCoverage());
    }

    private static void refuseEmptyClassEntries(PluginSettings settings) throws MojoExecutionException {
        refuseEmptyEntry("classesDirectories", settings.classesDirectories());
        refuseEmptyEntry("execFiles", settings.execFiles());
    }

    private static void refuseEmptyEntry(String parameter, List<?> entries) throws MojoExecutionException {
        if (entries.stream().anyMatch(Objects::isNull)) {
            throw new MojoExecutionException("fast-crap: %s has an empty entry".formatted(parameter));
        }
    }

    private static ScoringResult scored(PluginSettings settings, Log log, Scoring scoring)
            throws MojoExecutionException {
        final MojoExecutionException refused;
        try {
            final ScoringResult result = scoring.score();
            warn(settings, log, result.warnings());
            return result;
        } catch (InvalidInput e) {
            warn(settings, log, e.warnings());
            refused = failure(settings, e.getMessage());
        }
        throw refused;
    }

    private static MojoExecutionException failure(PluginSettings settings, String message) {
        return new MojoExecutionException(relativized(settings, message));
    }

    private static void warn(PluginSettings settings, Log log, List<String> warnings) {
        warnings.forEach(warning -> log.warn(relativized(settings, warning)));
    }

    static String version() {
        final String implemented = PluginRun.class.getPackage().getImplementationVersion();
        return implemented == null ? DEVELOPMENT_VERSION : implemented;
    }

    static List<String> publish(PluginSettings settings, Reports reports, ScoringResult result, RunMode mode,
                                Log log) throws MojoExecutionException {
        final List<String> lines = reports.consoleLines(result, shownFiles(settings), mode);
        lines.forEach(log::info);
        final MojoExecutionException notWritten;
        try {
            reports.write(result, files(settings));
            return lines;
        } catch (ReportNotWritten e) {
            notWritten = failure(settings, e.getMessage());
        }
        throw notWritten;
    }

    static ReportFiles files(PluginSettings settings) {
        return new ReportFiles(settings.project().getArtifactId(), scoredLocations(settings),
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
        return message.replace(settings.project().getBasedir() + File.separator, "")
                .replace("--sources", SOURCES).replace("--exclude", EXCLUDES);
    }

    private static void refuseWhenSomeAreAbsent(PluginSettings settings, List<Path> declared,
                                                List<Path> present) throws MojoExecutionException {
        if (!present.isEmpty() && present.size() < declared.size()) {
            final Path absent = declared.stream().filter(Files::notExists).findFirst().orElseThrow();
            throw new MojoExecutionException(NO_COVERAGE_FILE + shown(settings, List.of(absent)));
        }
    }

    private static List<Path> scoredLocations(PluginSettings settings) {
        if (settings.coverageReports().isEmpty()) {
            return classLocations(settings);
        }
        return paths(settings.coverageReports());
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
