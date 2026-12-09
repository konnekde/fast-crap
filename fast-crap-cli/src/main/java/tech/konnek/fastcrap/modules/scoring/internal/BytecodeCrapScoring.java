package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.CrapScoring;
import tech.konnek.fastcrap.modules.scoring.InvalidInput;
import tech.konnek.fastcrap.modules.scoring.MethodId;
import tech.konnek.fastcrap.modules.scoring.MethodScore;
import tech.konnek.fastcrap.modules.scoring.ScoringRequest;
import tech.konnek.fastcrap.modules.scoring.ScoringResult;
import tech.konnek.fastcrap.modules.scoring.Summary;

import org.jacoco.core.analysis.IMethodCoverage;
import org.objectweb.asm.tree.MethodNode;

import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

public final class BytecodeCrapScoring implements CrapScoring {

    private static final double PERCENT = 100.0;

    @Override
    public ScoringResult score(ScoringRequest request) throws InvalidInput {
        final List<ClassFile> classes = ClassFiles.read(request.classLocations(), request.filter()).stream()
                .filter(file -> !MethodSet.scored(file).isEmpty()).toList();
        if (classes.isEmpty()) {
            throw new InvalidInput("fast-crap: no methods to score in "
                    + request.classLocations().stream().map(Path::toString).collect(Collectors.joining(", ")));
        }
        final Analysis analysis = ExecCoverage.load(request.execFiles()).analyze(classes);
        Coverage.requireLineNumbers(request.coverage(), classes, analysis);
        final List<MethodScore> scores = classes.stream()
                .flatMap(file -> MethodSet.scored(file).stream()
                        .map(method -> score(file, method, analysis, request)))
                .sorted(Comparator.comparingDouble(MethodScore::crap).reversed()
                        .thenComparing(score -> score.id().displayName()))
                .toList();
        return new ScoringResult(scores, summary(scores, request));
    }

    private static Summary summary(List<MethodScore> scores, ScoringRequest request) {
        final int above = (int) scores.stream().filter(MethodScore::aboveThreshold).count();
        return new Summary(scores.size(), above, highest(scores),
                scores.stream().mapToDouble(MethodScore::crapLoad).sum(), PERCENT * above / scores.size(),
                request.threshold(), request.coverage());
    }

    private static double highest(List<MethodScore> scores) {
        return scores.stream().mapToDouble(MethodScore::crap).max().orElse(0);
    }

    private static MethodScore score(ClassFile file, MethodNode method, Analysis analysis, ScoringRequest request) {
        final MethodId id = new MethodId(file.name(), method.name, method.desc,
                Names.displayName(file.name(), method.name, method.desc));
        final int complexity = Complexity.of(method);
        final double coverage = Coverage.ratio(methodCoverage(analysis, file, method), request.coverage(),
                analysis.loadedClasses().contains(file.name()));
        final double crap = Crap.score(complexity, coverage);
        return new MethodScore(id, complexity, coverage, crap,
                Crap.load(complexity, coverage, request.threshold()), crap > request.threshold());
    }

    private static IMethodCoverage methodCoverage(Analysis analysis, ClassFile file, MethodNode method) {
        return analysis.byClass().get(file.name()).getMethods().stream()
                .filter(candidate -> candidate.getName().equals(method.name) && candidate.getDesc().equals(method.desc))
                .findFirst().orElse(null);
    }
}
