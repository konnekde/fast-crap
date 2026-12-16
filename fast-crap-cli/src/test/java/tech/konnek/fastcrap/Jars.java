package tech.konnek.fastcrap;

import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.jar.*;
import java.util.stream.Stream;

public final class Jars {

    private Jars() {
    }

    public static Path pack(Path jar, Path directory) throws IOException {
        final List<Path> files;
        try (Stream<Path> walk = Files.walk(directory)) {
            files = walk.filter(Files::isRegularFile).sorted().toList();
        }
        Files.createDirectories(jar.getParent());
        try (OutputStream file = Files.newOutputStream(jar); JarOutputStream out = new JarOutputStream(file)) {
            for (final Path path : files) {
                out.putNextEntry(new JarEntry(directory.relativize(path).toString().replace(File.separatorChar, '/')));
                Files.copy(path, out);
                out.closeEntry();
            }
        }
        return jar;
    }
}
