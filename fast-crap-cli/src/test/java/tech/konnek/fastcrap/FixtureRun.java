package tech.konnek.fastcrap;

import java.io.ObjectInputStream;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * Child-JVM entry point of {@link FixtureBuild}: invokes the static method named by the arguments, with the
 * argument values read serialized from standard input.
 */
public final class FixtureRun {

    private FixtureRun() {
    }

    public static void main(String[] args) throws Exception {
        final Object[] arguments;
        try (ObjectInputStream stdin = new ObjectInputStream(System.in)) {
            arguments = (Object[]) stdin.readObject();
        }
        final Method method = Arrays.stream(Class.forName(args[0]).getDeclaredMethods())
                .filter(candidate -> candidate.getName().equals(args[1]))
                .findFirst().orElseThrow();
        method.invoke(null, arguments);
    }
}
