package tech.konnek.fastcrap.modules.scoring.internal;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.StreamSupport;

final class Complexity {

    private Complexity() {
    }

    static int of(MethodNode method) {
        final Set<AbstractInsnNode> generated = JavacPatterns.generatedDecisions(method);
        return 1 + StreamSupport.stream(method.instructions.spliterator(), false)
                .filter(instruction -> !generated.contains(instruction))
                .mapToInt(Complexity::decisions).sum();
    }

    private static int decisions(AbstractInsnNode instruction) {
        return switch (instruction) {
            case TableSwitchInsnNode table -> targets(table.labels, table.dflt) - 1;
            case LookupSwitchInsnNode lookup -> targets(lookup.labels, lookup.dflt) - 1;
            case JumpInsnNode jump when jump.getOpcode() != Opcodes.GOTO && jump.getOpcode() != Opcodes.JSR -> 1;
            default -> 0;
        };
    }

    private static int targets(List<LabelNode> caseTargets, LabelNode defaultTarget) {
        final Set<LabelNode> distinct = new HashSet<>(caseTargets);
        distinct.add(defaultTarget);
        return distinct.size();
    }
}
