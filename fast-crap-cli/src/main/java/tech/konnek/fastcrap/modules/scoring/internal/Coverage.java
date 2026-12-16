package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.*;

import org.jacoco.core.analysis.*;

import java.util.*;
import java.util.stream.Collectors;

final class Coverage {

    private static final String WITHOUT_LINE_NUMBERS = "fast-crap: %s.class was compiled without line numbers; "
            + "use --coverage instruction or compile with -g";

    private Coverage() {
    }

    static void requireLineNumbers(CoverageKind kind, List<ClassFile> classes, Analysis analysis)
            throws InvalidInput {
        if (kind != CoverageKind.LINE) {
            return;
        }
        final Optional<String> without = classes.stream().map(ClassFile::name).sorted()
                .filter(name -> lacksLineNumbers(analysis.byClass().get(name))).findFirst();
        if (without.isPresent()) {
            throw new InvalidInput(WITHOUT_LINE_NUMBERS.formatted(without.get().replace('.', '/')));
        }
    }

    private static boolean lacksLineNumbers(IClassCoverage coverage) {
        return coverage.getInstructionCounter().getTotalCount() > 0 && coverage.getLineCounter().getTotalCount() == 0;
    }

    static double ratio(IMethodCoverage method, CoverageKind kind, boolean classLoaded) {
        if (method == null) {
            return allOrNothing(classLoaded);
        }
        return switch (kind) {
            case INSTRUCTION -> method.getInstructionCounter().getCoveredRatio();
            case LINE -> method.getLineCounter().getCoveredRatio();
            case BRANCH -> branchRatio(method);
        };
    }

    private static double branchRatio(IMethodCoverage method) {
        if (method.getBranchCounter().getTotalCount() == 0) {
            return allOrNothing(method.getInstructionCounter().getCoveredCount() > 0);
        }
        return method.getBranchCounter().getCoveredRatio();
    }

    static double sourceRatio(CoverageKind kind, FileCoverage owned) {
        final Collection<Long> counted = counted(kind, owned);
        final List<Count> calls = owned.calls();
        final boolean called = calls.stream().anyMatch(call -> call.hits() > 0);
        if (counted.isEmpty() || !called && !calls.isEmpty()) {
            return allOrNothing(called);
        }
        return (double) counted.stream().filter(hits -> hits > 0).count() / counted.size();
    }

    private static Collection<Long> counted(CoverageKind kind, FileCoverage owned) {
        return switch (kind) {
            case INSTRUCTION -> owned.statements().stream().map(Count::hits).toList();
            case BRANCH -> owned.branches().stream().map(Branch::hits).toList();
            case LINE -> owned.statements().stream()
                    .collect(Collectors.toMap(count -> count.at().line(), Count::hits, Math::max)).values();
        };
    }

    private static double allOrNothing(boolean covered) {
        return covered ? 1.0 : 0.0;
    }
}
