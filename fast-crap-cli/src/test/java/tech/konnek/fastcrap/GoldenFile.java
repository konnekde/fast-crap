package tech.konnek.fastcrap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** An expected report file under {@code src/test/resources/reports}. */
public final class GoldenFile {

    private GoldenFile() {
    }

    public static String read(String name) throws IOException {
        try (var stream = GoldenFile.class.getResourceAsStream("/reports/" + name)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
