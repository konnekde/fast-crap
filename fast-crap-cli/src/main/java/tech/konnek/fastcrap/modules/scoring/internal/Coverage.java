package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.CoverageKind;
import tech.konnek.fastcrap.modules.scoring.InvalidInput;

import org.jacoco.core.analysis.IClassCoverage;
import org.jacoco.core.analysis.IMethodCoverage;

import java.util.List;
import java.util.Optional;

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

    static double sourceRatio(List<Count> statements, List<Count> calls) {
        final boolean called = calls.stream().anyMatch(call -> call.hits() > 0);
        if (statements.isEmpty() || !called && !calls.isEmpty()) {
            return allOrNothing(called);
        }
        return (double) statements.stream().filter(statement -> statement.hits() > 0).count() / statements.size();
    }

    private static double allOrNothing(boolean covered) {
        return covered ? 1.0 : 0.0;
    }
}
