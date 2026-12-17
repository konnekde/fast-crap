package tech.konnek.fastcrap.modules.scoring.internal.istanbul;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import com.fasterxml.jackson.core.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** One file of an Istanbul report: the keys the reader uses, read in any order. */
final class Entry {

    private static final String PATH = "path";

    private static final String STATEMENT_MAP = "statementMap";

    private static final String FN_MAP = "fnMap";

    private static final String START = "start";

    private static final String DECL = "decl";

    private static final String LINE = "line";

    private static final Set<String> UNIQUE_KEYS = Set.of(PATH, STATEMENT_MAP, "s", FN_MAP, "f", Branches.MAP,
            Branches.COUNTS);

    private final Path base;

    private String path;

    private Map<String, Span> statementMap;

    private Map<String, Long> statements;

    private Map<String, Span> fnMap = Map.of();

    private Map<String, Long> functions = Map.of();

    private final Branches branches = new Branches();

    Entry(String key, Path base) {
        path = key;
        this.base = base;
    }

    void read(JsonParser json) throws IOException {
        final Set<String> seen = new HashSet<>();
        while (json.nextToken() == JsonToken.FIELD_NAME) {
            final String name = json.currentName();
            json.nextToken();
            if (UNIQUE_KEYS.contains(name) && !seen.add(name)) {
                throw new IOException("an entry repeats the key " + name);
            }
            field(json, name);
        }
    }

    private void field(JsonParser json, String name) throws IOException {
        switch (name) {
            case PATH -> path = json.getText();
            case STATEMENT_MAP -> statementMap = spans(json, name, START);
            case "s" -> statements = counts(json, name);
            default -> functionField(json, name);
        }
    }

    private void functionField(JsonParser json, String name) throws IOException {
        switch (name) {
            case FN_MAP -> fnMap = spans(json, name, DECL);
            case "f" -> functions = counts(json, name);
            default -> branches.field(json, name);
        }
    }

    Optional<FileCoverage> coverage() throws IOException {
        if (statementMap == null || statements == null) {
            return Optional.empty();
        }
        partners(STATEMENT_MAP, statementMap.keySet(), "s", statements.keySet());
        partners(FN_MAP, fnMap.keySet(), "f", functions.keySet());
        return Optional.of(new FileCoverage(location(), hits(lineShaped(statementMap), statements),
                hits(starts(fnMap), functions), branches.hits()));
    }

    private Path location() throws IOException {
        try {
            return base.resolve(path).normalize();
        } catch (InvalidPathException e) {
            throw new IOException(e.getMessage(), e);
        }
    }

    static void partners(String mapName, Set<String> mapped, String countName, Set<String> counted)
            throws IOException {
        for (String key : counted) {
            if (!mapped.contains(key)) {
                throw new IOException("%s %s has no %s entry".formatted(countName, key, mapName));
            }
        }
        for (String key : mapped) {
            if (!counted.contains(key)) {
                throw new IOException("%s %s has no %s count".formatted(mapName, key, countName));
            }
        }
    }

    private static Map<String, Position> starts(Map<String, Span> spans) {
        final Map<String, Position> starts = new LinkedHashMap<>();
        spans.forEach((key, span) -> starts.put(key, span.start()));
        return starts;
    }

    private static Map<String, Position> lineShaped(Map<String, Span> spans) {
        final boolean wholeLines = spans.values().stream().allMatch(Span::isWholeLine);
        final Map<String, Position> starts = new LinkedHashMap<>();
        spans.forEach((key, span) -> starts.put(key,
                wholeLines ? new Position(span.start().line(), 0) : span.start()));
        return starts;
    }

    private static List<Count> hits(Map<String, Position> starts, Map<String, Long> counts) {
        final Map<Position, Long> hits = new LinkedHashMap<>();
        starts.forEach((key, at) -> hits.merge(at, counts.get(key), Math::max));
        return Count.of(hits);
    }

    static Map<String, Span> spans(JsonParser json, String mapName, String startName) throws IOException {
        final Map<String, Span> spans = new LinkedHashMap<>();
        while (json.nextToken() == JsonToken.FIELD_NAME) {
            final String key = json.currentName();
            json.nextToken();
            final Span span = spanOf(json, startName);
            if (span.start() == null) {
                throw new IOException("%s %s has no %s".formatted(mapName, key, startName));
            }
            if (spans.put(key, span) != null) {
                throw repeated(mapName, key);
            }
        }
        return spans;
    }

    private static Span spanOf(JsonParser json, String nested) throws IOException {
        Span span = new Span(null, 0);
        while (json.nextToken() == JsonToken.FIELD_NAME) {
            final String name = json.currentName();
            json.nextToken();
            switch (name) {
                case START -> span = new Span(position(json), span.endLine());
                case "end" -> span = new Span(span.start(), lineOf(json));
                default -> span = name.equals(nested) ? spanOf(json, START) : skipped(json, span);
            }
        }
        return span;
    }

    private static Span skipped(JsonParser json, Span span) throws IOException {
        json.skipChildren();
        return span;
    }

    private static Position position(JsonParser json) throws IOException {
        int line = 0;
        int column = 0;
        while (json.nextToken() == JsonToken.FIELD_NAME) {
            final String name = json.currentName();
            json.nextToken();
            switch (name) {
                case LINE -> line = json.getIntValue();
                case "column" -> column = json.getIntValue();
                default -> json.skipChildren();
            }
        }
        return new Position(line, column + 1);
    }

    private static int lineOf(JsonParser json) throws IOException {
        int line = 0;
        while (json.nextToken() == JsonToken.FIELD_NAME) {
            final String name = json.currentName();
            json.nextToken();
            if (LINE.equals(name)) {
                line = json.getIntValue();
            } else {
                json.skipChildren();
            }
        }
        return line;
    }

    private static Map<String, Long> counts(JsonParser json, String name) throws IOException {
        final Map<String, Long> counts = new LinkedHashMap<>();
        while (json.nextToken() == JsonToken.FIELD_NAME) {
            final String key = json.currentName();
            json.nextToken();
            if (counts.put(key, wholeNumber(json, "%s %s".formatted(name, key))) != null) {
                throw repeated(name, key);
            }
        }
        return counts;
    }

    static long wholeNumber(JsonParser json, String what) throws IOException {
        if (json.currentToken() != JsonToken.VALUE_NUMBER_INT || json.getLongValue() < 0) {
            throw new IOException("%s is not a whole number of at least 0".formatted(what));
        }
        return json.getLongValue();
    }

    static IOException repeated(String where, String key) {
        return new IOException("%s repeats the key %s".formatted(where, key));
    }

    record Span(Position start, int endLine) {

        boolean isWholeLine() {
            return start.column() == 1 && endLine == start.line();
        }
    }
}
