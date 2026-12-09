package tech.konnek.fastcrap.modules.reports.internal.xml;

import tech.konnek.fastcrap.modules.scoring.MethodScore;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.DoubleStream;

/** The figures crap4j's {@code stats} element holds that {@code Summary} does not. */
record Crap4jStats(double totalCrap, double average, double median, double stdDev, Map<Bucket, Integer> histogram) {

    static Crap4jStats of(List<MethodScore> scores) {
        final double[] crap = scores.stream().mapToDouble(MethodScore::crap).sorted().toArray();
        final double total = DoubleStream.of(crap).sum();
        final double average = total / crap.length;
        final double variance = DoubleStream.of(crap).map(value -> Math.pow(value - average, 2)).sum() / crap.length;
        final Map<Bucket, Integer> histogram = new EnumMap<>(Bucket.class);
        for (final Bucket bucket : Bucket.values()) {
            histogram.put(bucket, bucket.count(crap));
        }
        return new Crap4jStats(total, average, median(crap), Math.sqrt(variance), histogram);
    }

    private static double median(double[] sorted) {
        final int middle = sorted.length / 2;
        if (sorted.length % 2 == 0) {
            return (sorted[middle - 1] + sorted[middle]) / 2;
        }
        return sorted[middle];
    }
}
