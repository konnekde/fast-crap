package tech.konnek.fastcrap.modules.scoring.internal;

import tech.konnek.fastcrap.modules.scoring.ClassFilter;
import tech.konnek.fastcrap.modules.scoring.InvalidInput;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;

final class ClassFiles {

    private static final String CLASS_SUFFIX = ".class";

    private static final String JAR_SUFFIX = ".jar";

    private static final String META_INF = "META-INF/";

    private static final List<String> NOT_CLASSES = List.of("module-info.class", "package-info.class");

    private static final String PREFIX = "fast-crap: ";

    private static final int UNSIGNED_SHORT = 0xFFFF;

    private static final int MAGIC = 0xCAFEBABE;

    private static final int MAX_CLASS_FILE_MIB = 64;

    private static final int BYTES_PER_MIB = 1024 * 1024;

    private static final int MAX_CLASS_FILE_BYTES = MAX_CLASS_FILE_MIB * BYTES_PER_MIB;

    private static final int HEADER_LENGTH = 8;

    private static final int MAJOR_VERSION_OFFSET = 6;

    private static final int JAVA_1_MAJOR = 44;

    private static final int FIRST_READABLE_MAJOR = JAVA_1_MAJOR + 21;

    private ClassFiles() {
    }

    static List<ClassFile> read(List<Path> locations, ClassFilter filter) throws InvalidInput {
        final List<ClassFile> files = new ArrayList<>();
        final Map<String, Path> locationOf = new HashMap<>();
        final TreeMap<String, String> clashes = new TreeMap<>();
        for (final Path location : locations) {
            for (final ClassFile file : classFilesUnder(location, filter)) {
                final Path first = locationOf.putIfAbsent(file.name(), location);
                if (first != null) {
                    clashes.putIfAbsent(file.name(), first + " and " + location);
                }
                files.add(file);
            }
        }
        refuseFirstOf(clashes);
        return files;
    }

    private static void refuseFirstOf(TreeMap<String, String> clashes) throws InvalidInput {
        if (!clashes.isEmpty()) {
            final Map.Entry<String, String> clash = clashes.firstEntry();
            throw new InvalidInput(PREFIX + clash.getKey() + " is in both " + clash.getValue()
                    + "; give each class once");
        }
    }

    private static List<ClassFile> classFilesUnder(Path location, ClassFilter filter) throws InvalidInput {
        if (!Files.exists(location)) {
            throw new InvalidInput("fast-crap: no class files at " + location);
        }
        if (Files.isRegularFile(location) && location.toString().endsWith(JAR_SUFFIX)) {
            return classFilesInJar(location, filter);
        }
        final List<Path> paths;
        try (Stream<Path> walk = Files.walk(location)) {
            paths = walk.filter(path -> path.toString().endsWith(CLASS_SUFFIX))
                    .filter(path -> ClassPatterns.accepts(filter, classNameOf(location.relativize(path).toString())))
                    .sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        final List<ClassFile> files = new ArrayList<>();
        for (final Path path : paths) {
            files.add(parse(location.relativize(path).toString(), path.toString(), bytesOf(path)));
        }
        return files;
    }

    private static List<ClassFile> classFilesInJar(Path jar, ClassFilter filter) throws InvalidInput {
        final List<ClassFile> files = new ArrayList<>();
        try (JarFile archive = new JarFile(jar.toFile())) {
            final List<JarEntry> entries = archive.stream().filter(ClassFiles::isReadFromJar)
                    .filter(entry -> ClassPatterns.accepts(filter, classNameOf(entry.getName())))
                    .sorted(Comparator.comparing(JarEntry::getName)).toList();
            for (final JarEntry entry : entries) {
                final String shown = jar + "!/" + entry.getName();
                try (InputStream in = archive.getInputStream(entry)) {
                    final byte[] bytes = in.readNBytes(MAX_CLASS_FILE_BYTES + 1);
                    if (bytes.length > MAX_CLASS_FILE_BYTES) {
                        throw unreadable(shown, "it is larger than %d MiB".formatted(MAX_CLASS_FILE_MIB));
                    }
                    files.add(parse(shown, shown, bytes));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return files;
    }

    private static String classNameOf(String classFilePath) {
        return classFilePath.substring(0, classFilePath.length() - CLASS_SUFFIX.length())
                .replace('/', '.').replace(File.separatorChar, '.');
    }

    private static boolean isReadFromJar(JarEntry entry) {
        final String name = entry.getName();
        return name.endsWith(CLASS_SUFFIX) && !name.startsWith(META_INF)
                && !NOT_CLASSES.contains(name.substring(name.lastIndexOf('/') + 1));
    }

    private static ClassFile parse(String relativePath, String shown, byte[] bytes) throws InvalidInput {
        if (bytes.length == 0) {
            throw unreadable(shown, "the file is empty");
        }
        final ByteBuffer header = ByteBuffer.wrap(bytes);
        if (bytes.length < HEADER_LENGTH || header.getInt() != MAGIC) {
            throw unreadable(shown, "it does not start with the class file magic number");
        }
        final int major = header.getShort(MAJOR_VERSION_OFFSET) & UNSIGNED_SHORT;
        if (major < FIRST_READABLE_MAJOR) {
            throw new InvalidInput(PREFIX + relativePath + " is compiled for Java " + (major - JAVA_1_MAJOR)
                    + " (class version " + major + "); fast-crap scores Java 21 and newer");
        }
        final ClassNode node = new ClassNode();
        try {
            new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
        } catch (IllegalArgumentException e) {
            throw new InvalidInput(PREFIX + relativePath + " has class version " + major
                    + ", newer than this fast-crap release reads; update fast-crap");
        } catch (RuntimeException e) {
            throw unreadable(shown, "it is truncated or corrupt");
        }
        return new ClassFile(relativePath, node.name.replace('/', '.'), bytes, node);
    }

    private static byte[] bytesOf(Path path) {
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static InvalidInput unreadable(String shown, String reason) {
        return new InvalidInput(PREFIX + shown + " is not a readable class file (" + reason + ")");
    }
}
