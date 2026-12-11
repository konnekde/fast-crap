package tech.konnek.fastcrap.modules.scoring.internal.istanbul;

import tech.konnek.fastcrap.modules.scoring.internal.CoverageReader;
import tech.konnek.fastcrap.modules.scoring.internal.FileCoverage;
import tech.konnek.fastcrap.modules.scoring.internal.UnreadableReport;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParseException;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class IstanbulFormat implements CoverageReader {

    private static final JsonFactory FACTORY = new JsonFactory();

    @Override
    public Optional<List<FileCoverage>> read(byte[] report) throws UnreadableReport {
        try (JsonParser json = FACTORY.createParser(report)) {
            if (!startsObject(json)) {
                return Optional.empty();
            }
            final Optional<List<FileCoverage>> files = files(json);
            if (files.isPresent() && json.nextToken() != null) {
                throw new IOException("unexpected content after the top-level object");
            }
            return files;
        } catch (IOException e) {
            throw new UnreadableReport(e.getMessage());
        }
    }

    private static boolean startsObject(JsonParser json) throws IOException {
        try {
            return json.nextToken() == JsonToken.START_OBJECT;
        } catch (JsonParseException e) {
            return false;
        }
    }

    private static Optional<List<FileCoverage>> files(JsonParser json) throws IOException {
        final List<FileCoverage> files = new ArrayList<>();
        final Set<String> seen = new HashSet<>();
        while (json.nextToken() == JsonToken.FIELD_NAME) {
            final String key = json.currentName();
            if (!seen.add(key)) {
                throw new IOException("the report repeats the key " + key);
            }
            final Optional<FileCoverage> file = json.nextToken() == JsonToken.START_OBJECT ? file(json, key)
                    : Optional.empty();
            if (file.isEmpty() && files.isEmpty()) {
                return Optional.empty();
            }
            files.add(file.orElseThrow(() -> new IOException("the entry " + key + " has no statementMap or s")));
        }
        return Optional.of(files);
    }

    private static Optional<FileCoverage> file(JsonParser json, String key) throws IOException {
        final Entry entry = new Entry(key);
        entry.read(json);
        return entry.coverage();
    }
}
