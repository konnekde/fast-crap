package tech.konnek.fastcrap.modules.scoring.internal.istanbul;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import com.fasterxml.jackson.core.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;

public final class IstanbulFormat implements CoverageReader {

    private static final JsonFactory FACTORY = new JsonFactory();

    @Override
    public Optional<CoverageFiles> read(byte[] report, Path base) throws UnreadableReport {
        try (JsonParser json = FACTORY.createParser(report)) {
            if (!startsObject(json)) {
                return Optional.empty();
            }
            final Optional<List<FileCoverage>> files = files(json, base);
            if (files.isPresent() && json.nextToken() != null) {
                throw new UnreadableReport("unexpected content after the top-level object");
            }
            return files.map(CoverageFiles::ofStatements);
        } catch (IOException e) {
            throw new UnreadableReport(e.getMessage(), e);
        }
    }

    private static boolean startsObject(JsonParser json) throws IOException {
        try {
            return json.nextToken() == JsonToken.START_OBJECT;
        } catch (JsonParseException e) {
            return false;
        }
    }

    private static Optional<List<FileCoverage>> files(JsonParser json, Path base) throws IOException {
        final List<FileCoverage> files = new ArrayList<>();
        final Set<String> seen = new HashSet<>();
        while (json.nextToken() == JsonToken.FIELD_NAME) {
            final String key = unrepeatedKey(json, seen);
            final Optional<FileCoverage> file = file(json, key, base);
            if (file.isEmpty() && files.isEmpty()) {
                return Optional.empty();
            }
            files.add(file.orElseThrow(() -> new IOException("the entry " + key + " has no statementMap or s")));
        }
        return Optional.of(files);
    }

    private static String unrepeatedKey(JsonParser json, Set<String> seen) throws IOException {
        final String key = json.currentName();
        if (!seen.add(key)) {
            throw new IOException("the report repeats the key " + key);
        }
        return key;
    }

    private static Optional<FileCoverage> file(JsonParser json, String key, Path base) throws IOException {
        if (json.nextToken() != JsonToken.START_OBJECT) {
            return Optional.empty();
        }
        final Entry entry = new Entry(key, base);
        entry.read(json);
        return entry.coverage();
    }
}
