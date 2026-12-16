package tech.konnek.fastcrap.modules.scoring.internal;

import java.util.*;

/** One arm of a branching construct: how often it ran, found by where its construct starts and which arm it is. */
public record Branch(Id id, long hits) {

    /** A report that counts more arms than this on one line is refused, not expanded. */
    public static final int MOST_ARMS_ON_A_LINE = 10_000;

    /** The construct is "" where a report writes a line with a number of arms and no construct of its own. */
    public record Id(Position at, String construct, int arm) {
    }

    public static List<Branch> of(Map<Id, Long> hits) {
        return hits.entrySet().stream().map(entry -> new Branch(entry.getKey(), entry.getValue())).toList();
    }

    /** The arms of a line that reports how many of its branches ran, not which: the first ones count as run. */
    public static Map<Id, Long> armsOnLine(Position line, long covered, long total) {
        final Map<Id, Long> arms = new LinkedHashMap<>();
        for (int arm = 0; arm < total; arm++) {
            arms.put(new Id(line, "", arm), arm < covered ? 1L : 0L);
        }
        return arms;
    }

    public Position at() {
        return id.at();
    }
}
