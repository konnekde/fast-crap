package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.List;
import java.util.Map;

public record Count(Position at, long hits) {

    public static List<Count> of(Map<Position, Long> hits) {
        return hits.entrySet().stream().map(entry -> new Count(entry.getKey(), entry.getValue())).toList();
    }
}
