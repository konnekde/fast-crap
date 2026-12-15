package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

public final class SourceCrapScoring implements SourceScoring {

    private static final int NOT_PARSED_FACTOR = 10;

    private static final String LINE_COVERAGE_WARNING = "fast-crap: %s is a Cobertura report, which has no "
            + "statements; its files are scored by line coverage";

    private final CoverageReader coverage;

    private final FunctionLister lister;

    public SourceCrapScoring(CoverageReader coverage, FunctionLister lister) {
        this.coverage = coverage;
        this.lister = lister;
    }

    @Override
    public ScoringResult score(SourceScoringRequest request) throws InvalidInput {
        final List<String> warnings = new ArrayList<>();
        final CoverageSet set = read(request.coverageReports(), new SourcePaths(request.sourceRoots()), warnings);
        final List<MethodScore> scores = new ArrayList<>();
        for (FileCoverage file : set.files()) {
            scores.addAll(scores(file, request.threshold(), warnings));
        }
        if (scores.isEmpty()) {
            throw new InvalidInput("fast-crap: no functions to score in " + request.coverageReports().stream()
                    .map(Path::toString).collect(Collectors.joining(", ")), warnings);
        }
        return Ranking.result(scores, request.threshold(), request.coverage(), warnings);
    }

    private CoverageSet read(List<Path> reports, SourcePaths paths, List<String> warnings) throws InvalidInput {
        final CoverageSet set = new CoverageSet();
        for (Path report : reports) {
            final CoverageFiles read = files(report);
            if (read.lineOnly()) {
                warnings.add(LINE_COVERAGE_WARNING.formatted(report));
            }
            set.add(resolved(read.files(), paths, report));
        }
        return set;
    }

    private List<FileCoverage> resolved(List<FileCoverage> files, SourcePaths paths, Path report)
            throws InvalidInput {
        final List<FileCoverage> resolved = new ArrayList<>();
        for (FileCoverage file : files) {
            resolved.add(lister.reads(file.file().toString())
                    ? new FileCoverage(paths.resolve(file.file(), report), file.statements(), file.calls())
                    : file);
        }
        return resolved;
    }

    private CoverageFiles files(Path report) throws InvalidInput {
        final byte[] bytes = bytes(report);
        if (new String(bytes, StandardCharsets.ISO_8859_1).isBlank()) {
            throw new InvalidInput("fast-crap: %s is empty; run the tests again".formatted(report));
        }
        try {
            return coverage.read(bytes).orElseThrow(() -> new InvalidInput(("fast-crap: %s is not a Clover XML, "
                    + "Cobertura XML or Istanbul JSON coverage report").formatted(report)));
        } catch (UnreadableReport e) {
            throw cannotRead(report, e.getMessage());
        }
    }

    private static byte[] bytes(Path report) throws InvalidInput {
        try {
            return Files.readAllBytes(report);
        } catch (IOException e) {
            throw cannotRead(report, e.getMessage());
        }
    }

    private static InvalidInput cannotRead(Path report, String cause) {
        return new InvalidInput("fast-crap: cannot read %s (%s)".formatted(report, cause));
    }

    private List<MethodScore> scores(FileCoverage file, double threshold, List<String> warnings)
            throws InvalidInput {
        final String shown = SourcePaths.shown(file.file());
        if (!lister.reads(shown)) {
            warnings.add("fast-crap: skipped %s -- not a PHP, JavaScript or TypeScript file".formatted(shown));
            return List.of();
        }
        try {
            return scored(lister.functions(shown, text(file.file())), file, threshold);
        } catch (UnparseableSource e) {
            return unparsed(shown, e.at(), e.getMessage(), threshold, warnings);
        } catch (ParseInterrupted e) {
            throw e;
        } catch (RuntimeException e) {
            return unparsed(shown, new Position(1, 1), "internal error: " + e, threshold, warnings);
        }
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
            throw cannotRead(file, e.getMessage());
        }
    }

    private static List<MethodScore> scored(List<SourceFunction> functions, FileCoverage file, double threshold) {
        final List<MethodScore> scores = new ArrayList<>();
        for (Map.Entry<SourceFunction, FileCoverage> owned : Ownership.split(functions, file).entrySet()) {
            scores.add(score(owned.getKey(), owned.getValue(), threshold));
        }
        return scores;
    }

    private static MethodScore notParsed(String shown, double threshold) {
        return new MethodScore(new MethodId(shown, "(not parsed)", "", shown + " (not parsed)", shown), 0, 0.0,
                NOT_PARSED_FACTOR * threshold, NOT_PARSED_FACTOR, true);
    }

    private static MethodScore score(SourceFunction function, FileCoverage owned, double threshold) {
        final double ratio = Coverage.sourceRatio(owned.statements(), owned.calls());
        final double crap = Crap.score(function.complexity(), ratio);
        final MethodId id = new MethodId(function.container(), function.name(), "", function.displayName(),
                function.file());
        return new MethodScore(id, function.complexity(), ratio, crap,
                Crap.load(function.complexity(), ratio, threshold), crap > threshold);
    }
}
