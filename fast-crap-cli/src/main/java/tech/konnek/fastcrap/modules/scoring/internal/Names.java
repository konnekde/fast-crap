package tech.konnek.fastcrap.modules.scoring.internal;

import org.objectweb.asm.Type;

import java.util.Arrays;
import java.util.stream.Collectors;

final class Names {

    private Names() {
    }

    static String displayName(String className, String methodName, String descriptor) {
        final String parameters = Arrays.stream(Type.getArgumentTypes(descriptor))
                .map(Names::sourceName)
                .collect(Collectors.joining(", "));
        return "%s#%s(%s)".formatted(className, methodName, parameters);
    }

    private static String sourceName(Type type) {
        return switch (type.getSort()) {
            case Type.ARRAY -> sourceName(type.getElementType()) + "[]".repeat(type.getDimensions());
            case Type.OBJECT -> type.getClassName().substring(type.getClassName().lastIndexOf('.') + 1)
                    .replace('$', '.');
            default -> type.getClassName();
        };
    }
}
