package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.*;
import tech.konnek.fastcrap.utils.PathText;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

public final class SourceCrapScoring implements SourceScoring {

    private static final int NOT_PARSED_FACTOR = 10;

    private static final String LINE_COVERAGE_WARNING = "fast-crap: %s is a Cobertura report, which has no "
            + "statements; its files are scored by line coverage";

    private static final String NO_BRANCH_WARNING = "fast-crap: %s has no branch coverage; its functions score 100%% "
            + "if called, else 0%%";

    private final CoverageReader coverage;

    private final FunctionLister lister;

    public SourceCrapScoring(CoverageReader coverage, FunctionLister lister) {
        this.coverage = coverage;
        this.lister = lister;
    }

    @Override
    public ScoringResult score(SourceScoringRequest request) throws InvalidInput {
        final List<String> warnings = new ArrayList<>();
        final SourcePaths paths = new SourcePaths(request.base(), request.sourceRoots());
        final CoverageSet set = read(request, paths, warnings);
        final List<MethodScore> scores = new ArrayList<>();
        for (FileCoverage file : set.files()) {
            scores.addAll(scores(file, paths, request.threshold(), request.coverage(), warnings));
        }
        if (scores.isEmpty()) {
            throw new InvalidInput("fast-crap: no functions to score in " + request.coverageReports().stream()
                    .map(PathText::slashed).collect(Collectors.joining(", ")), warnings);
        }
        return Ranking.result(scores, request.threshold(), request.coverage(), warnings);
    }

    private CoverageSet read(SourceScoringRequest request, SourcePaths paths, List<String> warnings)
            throws InvalidInput {
        final CoverageSet set = new CoverageSet();
        for (Path report : request.coverageReports()) {
            final CoverageFiles read = files(report, request.base());
            warn(read, request.coverage(), report, warnings);
            set.add(resolved(read.files(), paths, request.filter(), report));
        }
        return set;
    }

    private static void warn(CoverageFiles read, CoverageKind kind, Path report, List<String> warnings) {
        switch (kind) {
            case INSTRUCTION -> addIf(read.lineOnly(), LINE_COVERAGE_WARNING, report, warnings);
            case LINE -> { }
            case BRANCH -> addIf(!read.hasBranches(), NO_BRANCH_WARNING, report, warnings);
        }
    }

    private static void addIf(boolean warned, String text, Path report, List<String> warnings) {
        if (warned) {
            warnings.add(text.formatted(PathText.slashed(report)));
        }
    }

    private List<FileCoverage> resolved(List<FileCoverage> files, SourcePaths paths, ClassFilter filter,
            Path report) throws InvalidInput {
        final List<FileCoverage> resolved = new ArrayList<>();
        for (FileCoverage file : files) {
            kept(file, paths, filter, report).ifPresent(resolved::add);
        }
        return resolved;
    }

    private Optional<FileCoverage> kept(FileCoverage file, SourcePaths paths, ClassFilter filter, Path report)
            throws InvalidInput {
        final boolean read = lister.reads(file.file().toString());
        final Optional<Path> found = found(read, file.file(), paths);
        final Path where = found.orElse(file.file());
        if (!ClassPatterns.acceptsPath(filter, paths.shown(where))) {
            return Optional.empty();
        }
        if (read && found.isEmpty()) {
            throw paths.missing(file.file(), report);
        }
        return Optional.of(new FileCoverage(where, file.statements(), file.calls(), file.branches()));
    }

    private static Optional<Path> found(boolean read, Path named, SourcePaths paths) {
        return read ? paths.find(named) : Optional.empty();
    }

    private CoverageFiles files(Path report, Path base) throws InvalidInput {
        final byte[] bytes = bytes(report);
        if (new String(bytes, StandardCharsets.ISO_8859_1).isBlank()) {
            throw new InvalidInput("fast-crap: %s is empty; run the tests again".formatted(PathText.slashed(report)));
        }
        try {
            return coverage.read(bytes, base).orElseThrow(() -> new InvalidInput(("fast-crap: %s is not a Clover XML, "
                    + "Cobertura XML or Istanbul JSON coverage report").formatted(PathText.slashed(report))));
        } catch (UnreadableReport e) {
            throw cannotRead(report, e);
        }
    }

    private static byte[] bytes(Path report) throws InvalidInput {
        try {
            return Files.readAllBytes(report);
        } catch (IOException e) {
            throw cannotRead(report, e);
        }
    }

    private static InvalidInput cannotRead(Path report, Exception cause) {
        return new InvalidInput("fast-crap: cannot read %s (%s)".formatted(PathText.slashed(report),
                cause.getMessage()), cause);
    }

    private List<MethodScore> scores(FileCoverage file, SourcePaths paths, double threshold, CoverageKind kind,
            List<String> warnings) throws InvalidInput {
        final String shown = paths.shown(file.file());
        if (!lister.reads(shown)) {
            return skipped(shown, "not a PHP, JavaScript or TypeScript file", warnings);
        }
        try {
            final String source = text(file.file());
            if (lister.generated(shown, source)) {
                return List.of();
            }
            return scored(lister.functions(shown, source), file, threshold, kind);
        } catch (UnparseableSource e) {
            return unparsed(shown, e.at(), e.getMessage(), threshold, warnings);
        } catch (SkippedSource e) {
            return skipped(shown, e.getMessage(), warnings);
        } catch (ParseInterrupted e) {
            throw e;
        } catch (IllegalStateException e) {
            return unparsed(shown, new Position(1, 1), "internal error: " + e, threshold, warnings);
        }
    }

    private static List<MethodScore> skipped(String shown, String reason, List<String> warnings) {
        warnings.add("fast-crap: skipped %s -- %s".formatted(shown, reason));
        return List.of();
    }

    private static List<MethodScore> unparsed(String shown, Position at, String reason, double threshold,
            List<String> warnings) {
        warnings.add(("fast-crap: cannot parse %s:%d:%d (%s); scored as 10 x the threshold -- "
                + "exclude it with --exclude").formatted(shown, at.line(), at.column(), reason));
        return List.of(notParsed(shown, threshold));
    }

    private static String text(Path file) throws InvalidInput {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).replaceFirst("^\\uFEFF", "")
                    .replace("\r\n", "\n").replace('\r', '\n');
        } catch (IOException e) {
            throw cannotRead(file, e);
        }
    }

    private static List<MethodScore> scored(List<SourceFunction> functions, FileCoverage file, double threshold,
            CoverageKind kind) {
        final List<MethodScore> scores = new ArrayList<>();
        for (Map.Entry<SourceFunction, FileCoverage> owned : Ownership.split(functions, file).entrySet()) {
            scores.add(score(owned.getKey(), owned.getValue(), threshold, kind));
        }
        return scores;
    }

    private static MethodScore notParsed(String shown, double threshold) {
        return new MethodScore(new MethodId(shown, "(not parsed)", "", shown + " (not parsed)", shown), 0, 0.0,
                NOT_PARSED_FACTOR * threshold, NOT_PARSED_FACTOR, true);
    }

    private static MethodScore score(SourceFunction function, FileCoverage owned, double threshold,
            CoverageKind kind) {
        final double ratio = Coverage.sourceRatio(kind, owned);
        final double crap = Crap.score(function.complexity(), ratio);
        final MethodId id = new MethodId(function.container(), function.name(), "", function.displayName(),
                function.file());
        return new MethodScore(id, function.complexity(), ratio, crap,
                Crap.load(function.complexity(), ratio, threshold), crap > threshold);
    }
}
