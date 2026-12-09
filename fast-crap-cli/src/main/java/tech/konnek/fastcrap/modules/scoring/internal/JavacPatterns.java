package tech.konnek.fastcrap.modules.scoring.internal;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

final class JavacPatterns {

    private static final String STRING = "java/lang/String";

    private static final String ASSERTIONS_DISABLED = "$assertionsDisabled";

    private static final Set<Integer> NULL_TESTS = Set.of(Opcodes.IFNULL, Opcodes.IFNONNULL);

    private JavacPatterns() {
    }

    static Set<AbstractInsnNode> generatedDecisions(MethodNode method) {
        final Stream<AbstractInsnNode> perInstruction = StreamSupport.stream(method.instructions.spliterator(), false)
                .flatMap(instruction -> Stream.of(stringSwitchDecisions(instruction),
                        resourceCloseGuard(instruction), assertionFlagJump(instruction),
                        alwaysTruePatternTest(instruction)).flatMap(Function.identity()));
        return Stream.concat(perInstruction, finallyHandlerCopies(method))
                .collect(Collectors.toCollection(() -> Collections.newSetFromMap(new IdentityHashMap<>())));
    }

    private static Stream<AbstractInsnNode> finallyHandlerCopies(MethodNode method) {
        final Set<AbstractInsnNode> walked = Collections.newSetFromMap(new IdentityHashMap<>());
        // A walk that meets a node an earlier walk covered stops: the rest of its path is already in the result.
        return method.tryCatchBlocks.stream().filter(block -> block.type == null)
                .flatMap(block -> Stream.iterate(block.handler.getNext(),
                        node -> node != null && node.getOpcode() != Opcodes.ATHROW, AbstractInsnNode::getNext)
                        .takeWhile(walked::add));
    }

    private static Stream<AbstractInsnNode> stringSwitchDecisions(AbstractInsnNode instruction) {
        return switch (instruction) {
            case TableSwitchInsnNode table when followsStringHashCode(table) -> hashSwitchBlock(table, table.dflt);
            case LookupSwitchInsnNode lookup when followsStringHashCode(lookup) ->
                    hashSwitchBlock(lookup, lookup.dflt);
            default -> Stream.empty();
        };
    }

    private static Stream<AbstractInsnNode> hashSwitchBlock(AbstractInsnNode hashSwitch, LabelNode end) {
        return Stream.concat(Stream.of(hashSwitch),
                Stream.iterate(hashSwitch.getNext(), node -> node != null && node != end, AbstractInsnNode::getNext)
                        .filter(JavacPatterns::followsStringEquals));
    }

    private static Stream<AbstractInsnNode> resourceCloseGuard(AbstractInsnNode instruction) {
        if (NULL_TESTS.contains(instruction.getOpcode()) && closesTestedVariable(instruction)) {
            return Stream.of(instruction);
        }
        return Stream.empty();
    }

    private static boolean closesTestedVariable(AbstractInsnNode nullTest) {
        return previousReal(nullTest) instanceof VarInsnNode tested && nextReal(nullTest) instanceof VarInsnNode closed
                && closed.var == tested.var && callsClose(nextReal(closed));
    }

    private static boolean callsClose(AbstractInsnNode instruction) {
        return instruction instanceof MethodInsnNode call && "close".equals(call.name);
    }

    private static Stream<AbstractInsnNode> assertionFlagJump(AbstractInsnNode instruction) {
        if (instruction.getOpcode() == Opcodes.IFNE && (previousReal(instruction) instanceof FieldInsnNode flag
                && ASSERTIONS_DISABLED.equals(flag.name)
                || previousReal(instruction) instanceof MethodInsnNode call
                && "desiredAssertionStatus".equals(call.name))) {
            return Stream.of(instruction);
        }
        return Stream.empty();
    }

    private static Stream<AbstractInsnNode> alwaysTruePatternTest(AbstractInsnNode instruction) {
        if (instruction.getOpcode() == Opcodes.IFEQ && previousReal(instruction) instanceof InsnNode constant
                && constant.getOpcode() == Opcodes.ICONST_1) {
            return Stream.of(instruction);
        }
        return Stream.empty();
    }

    private static boolean followsStringHashCode(AbstractInsnNode instruction) {
        return previousReal(instruction) instanceof MethodInsnNode call && STRING.equals(call.owner)
                && "hashCode".equals(call.name);
    }

    private static boolean followsStringEquals(AbstractInsnNode instruction) {
        return instruction.getOpcode() == Opcodes.IFEQ && previousReal(instruction) instanceof MethodInsnNode call
                && STRING.equals(call.owner) && "equals".equals(call.name);
    }

    private static AbstractInsnNode nextReal(AbstractInsnNode instruction) {
        AbstractInsnNode next = instruction.getNext();
        while (next != null && next.getOpcode() < 0) {
            next = next.getNext();
        }
        return next;
    }

    private static AbstractInsnNode previousReal(AbstractInsnNode instruction) {
        AbstractInsnNode previous = instruction.getPrevious();
        while (previous != null && previous.getOpcode() < 0) {
            previous = previous.getPrevious();
        }
        return previous;
    }
}
