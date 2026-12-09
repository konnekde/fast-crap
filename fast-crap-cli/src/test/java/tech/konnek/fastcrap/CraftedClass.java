package tech.konnek.fastcrap;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Writes {@code com.example.Crafted} with one static method whose instructions the caller lays out by hand. */
public final class CraftedClass {

    private static final int MAX_STACK = 8;

    private static final int MAX_LOCALS = 2;

    private CraftedClass() {
    }

    public static Path withMethod(Path dir, String method, Consumer<MethodVisitor> instructions) throws IOException {
        final ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "com/example/Crafted", null, "java/lang/Object", null);
        final MethodVisitor code = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, method, "()V", null,
                null);
        code.visitCode();
        instructions.accept(code);
        code.visitMaxs(MAX_STACK, MAX_LOCALS);
        code.visitEnd();
        writer.visitEnd();
        final Path file = dir.resolve("com/example/Crafted.class");
        Files.createDirectories(file.getParent());
        Files.write(file, writer.toByteArray());
        return dir;
    }
}
