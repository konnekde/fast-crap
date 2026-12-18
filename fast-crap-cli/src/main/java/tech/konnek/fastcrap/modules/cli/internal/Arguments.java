package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.reports.ReportFiles;
import tech.konnek.fastcrap.modules.scoring.*;

import java.nio.file.*;
import java.util.*;

record Arguments(ScoringTarget target, ReportFiles files) {

    private static final String CLASSES = "--classes";

    private static final String COVERAGE_REPORT = "--coverage-report";

    private static final String EXEC = "--exec";

    private static final String SOURCES = "--sources";

    private static final String NEEDS_A_VALUE = "fast-crap: %s needs a value";

    private static final Path DEFAULT_HTML = Path.of("target/reports/fast-crap/index.html");

    private static final String HTML = "--html";

    private static final String JSON = "--json";

    private static final String XML = "--xml";

    private static final String THRESHOLD = "--threshold";

    private static final String INCLUDE = "--include";

    private static final String EXCLUDE = "--exclude";

    private static final String COVERAGE = "--coverage";

    private static final Set<String> FLAGS_WITH_A_VALUE =
            Set.of(CLASSES, EXEC, COVERAGE_REPORT, SOURCES, THRESHOLD, HTML, JSON, XML, INCLUDE, EXCLUDE, COVERAGE);

    private static final Set<String> REPEATABLE = Set.of(CLASSES, EXEC, COVERAGE_REPORT, SOURCES, INCLUDE, EXCLUDE);

    static Arguments parse(String... args) throws UsageException, InvalidInput {
        final Map<String, List<String>> given = valuesByFlag(args);
        final List<Path> classes = paths(given, CLASSES);
        final List<Path> execs = paths(given, EXEC);
        final List<Path> reports = paths(given, COVERAGE_REPORT);
        final List<Path> sources = paths(given, SOURCES);
        checkTarget(classes, execs, reports, sources);
        checkDirectories(all(given, SOURCES));
        checkNotEmpty(all(given, INCLUDE), INCLUDE);
        checkNotEmpty(all(given, EXCLUDE), EXCLUDE);
        final double threshold = threshold(given);
        final CoverageKind coverage = coverage(given);
        final ClassFilter filter = new ClassFilter(all(given, INCLUDE), all(given, EXCLUDE));
        final Path html = first(given, HTML).map(Path::of).orElse(DEFAULT_HTML);
        final ScoringTarget target = reports.isEmpty()
                ? new ScoringTarget.FromBytecode(new ScoringRequest(classes, execs, threshold, coverage, filter))
                : new ScoringTarget.FromReports(
                        new SourceScoringRequest(reports, sources, threshold, coverage, filter, workingDirectory()));
        return new Arguments(target, new ReportFiles(workingDirectoryName(), reports.isEmpty() ? classes : reports,
                Optional.of(html), first(given, JSON).map(Path::of), first(given, XML).map(Path::of)));
    }

    private static void checkTarget(List<Path> classes, List<Path> execs, List<Path> reports, List<Path> sources)
            throws UsageException, InvalidInput {
        if (reports.isEmpty()) {
            checkBytecodeRun(classes, execs, sources);
        } else if (!classes.isEmpty() || !execs.isEmpty()) {
            throw new InvalidInput("fast-crap: --coverage-report cannot be combined with --classes or --exec; run "
                    + "fast-crap once per target, each with its own --threshold");
        }
    }

    private static void checkBytecodeRun(List<Path> classes, List<Path> execs, List<Path> sources)
            throws UsageException, InvalidInput {
        if (classes.isEmpty() || execs.isEmpty()) {
            throw new UsageException();
        }
        if (!sources.isEmpty()) {
            throw new InvalidInput("fast-crap: %s goes with %s, not with %s and %s".formatted(SOURCES,
                    COVERAGE_REPORT, CLASSES, EXEC));
        }
    }

    private static void checkDirectories(List<String> sources) throws UsageException, InvalidInput {
        for (String source : sources) {
            if (source.isEmpty()) {
                throw new UsageException(NEEDS_A_VALUE.formatted(SOURCES));
            }
            if (!Files.isDirectory(Path.of(source))) {
                throw new InvalidInput("fast-crap: %s %s is not a directory".formatted(SOURCES, source));
            }
        }
    }

    private static void checkNotEmpty(List<String> globs, String flag) throws UsageException {
        if (globs.contains("")) {
            throw new UsageException(NEEDS_A_VALUE.formatted(flag));
        }
    }

    private static Map<String, List<String>> valuesByFlag(String... args) throws UsageException {
        final Map<String, List<String>> given = new HashMap<>();
        for (int i = 0; i < args.length; i += 2) {
            final String flag = args[i];
            if (!FLAGS_WITH_A_VALUE.contains(flag)) {
                throw new UsageException();
            }
            if (i + 1 == args.length) {
                throw new UsageException(NEEDS_A_VALUE.formatted(flag));
            }
            final List<String> values = given.computeIfAbsent(flag, key -> new ArrayList<>());
            values.add(args[i + 1]);
            if (values.size() > 1 && !REPEATABLE.contains(flag)) {
                throw new UsageException("fast-crap: %s given twice".formatted(flag));
            }
        }
        return given;
    }

    private static List<String> all(Map<String, List<String>> given, String flag) {
        return given.getOrDefault(flag, List.of());
    }

    private static Optional<String> first(Map<String, List<String>> given, String flag) {
        return all(given, flag).stream().findFirst();
    }

    private static List<Path> paths(Map<String, List<String>> given, String flag) {
        return all(given, flag).stream().map(Path::of).toList();
    }

    private static double threshold(Map<String, List<String>> given) throws InvalidInput {
        return number(first(given, THRESHOLD).orElseThrow(() -> new InvalidInput(
                "fast-crap: --threshold is required, e.g. --threshold 30 (crap4j's classic value)")));
    }

    private static CoverageKind coverage(Map<String, List<String>> given) throws UsageException {
        final String text = first(given, COVERAGE).orElse(CoverageKind.INSTRUCTION.name());
        try {
            return CoverageKind.valueOf(text.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new UsageException(e);
        }
    }

    private static Path workingDirectory() {
        return Path.of("").toAbsolutePath();
    }

    private static String workingDirectoryName() {
        return Objects.toString(workingDirectory().getFileName(), "");
    }

    private static double number(String text) throws InvalidInput {
        final double value = parsed(text);
        if (value > 0) {
            return value;
        }
        throw new InvalidInput("fast-crap: --threshold must be a number above 0, got '" + text + "'");
    }

    private static double parsed(String text) {
        try {
            return Double.parseDouble(text);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
