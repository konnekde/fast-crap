package tech.konnek.fastcrap.modules.scoring.internal.istanbul;

import tech.konnek.fastcrap.modules.scoring.internal.*;

import com.fasterxml.jackson.core.*;

import java.io.IOException;
import java.util.*;

/** The branchMap and b of one Istanbul file: every arm is held where its construct starts, not where it is. */
final class Branches {

    static final String MAP = "branchMap";

    static final String COUNTS = "b";

    private static final String LOC = "loc";

    private Map<String, Entry.Span> map = Map.of();

    private Map<String, List<Long>> counts = Map.of();

    void field(JsonParser json, String name) throws IOException {
        switch (name) {
            case MAP -> map = Entry.spans(json, MAP, LOC);
            case COUNTS -> counts = armsByConstruct(json);
            default -> json.skipChildren();
        }
    }

    List<Branch> hits() throws IOException {
        Entry.partners(MAP, map.keySet(), COUNTS, counts.keySet());
        final Map<Branch.Id, Long> hits = new LinkedHashMap<>();
        counts.forEach((construct, arms) -> {
            for (int arm = 0; arm < arms.size(); arm++) {
                hits.put(new Branch.Id(map.get(construct).start(), construct, arm), arms.get(arm));
            }
        });
        return Branch.of(hits);
    }

    private static Map<String, List<Long>> armsByConstruct(JsonParser json) throws IOException {
        final Map<String, List<Long>> byConstruct = new LinkedHashMap<>();
        while (json.nextToken() == JsonToken.FIELD_NAME) {
            final String construct = json.currentName();
            if (json.nextToken() != JsonToken.START_ARRAY) {
                throw new IOException("%s %s is not a list".formatted(COUNTS, construct));
            }
            if (byConstruct.put(construct, arms(json, construct)) != null) {
                throw Entry.repeated(COUNTS, construct);
            }
        }
        return byConstruct;
    }

    private static List<Long> arms(JsonParser json, String construct) throws IOException {
        final List<Long> arms = new ArrayList<>();
        while (json.nextToken() != JsonToken.END_ARRAY) {
            arms.add(Entry.wholeNumber(json, "%s %s[%d]".formatted(COUNTS, construct, arms.size())));
        }
        return arms;
    }
}
