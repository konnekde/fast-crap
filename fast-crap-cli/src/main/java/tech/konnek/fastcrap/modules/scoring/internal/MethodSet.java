package tech.konnek.fastcrap.modules.scoring.internal;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

final class MethodSet {

    private static final String LAMBDA_PREFIX = "lambda$";

    private static final String GENERATED = "Generated";

    private MethodSet() {
    }

    static List<MethodNode> scored(ClassFile file) {
        if (isSet(file.node().access, Opcodes.ACC_SYNTHETIC)
                || isGenerated(file.node().visibleAnnotations, file.node().invisibleAnnotations)) {
            return List.of();
        }
        return file.node().methods.stream().filter(MethodSet::isScored).toList();
    }

    private static boolean isScored(MethodNode method) {
        return method.instructions.size() > 0 && !isSet(method.access, Opcodes.ACC_BRIDGE)
                && (!isSet(method.access, Opcodes.ACC_SYNTHETIC) || method.name.startsWith(LAMBDA_PREFIX))
                && !isGenerated(method.visibleAnnotations, method.invisibleAnnotations);
    }

    private static boolean isGenerated(List<AnnotationNode> visible, List<AnnotationNode> invisible) {
        return Stream.of(visible, invisible).filter(Objects::nonNull).flatMap(List::stream)
                .anyMatch(annotation -> simpleName(annotation.desc).contains(GENERATED));
    }

    private static String simpleName(String descriptor) {
        final String name = Type.getType(descriptor).getClassName();
        return name.substring(Math.max(name.lastIndexOf('.'), name.lastIndexOf('$')) + 1);
    }

    private static boolean isSet(int access, int flag) {
        return (access & flag) != 0;
    }
}
