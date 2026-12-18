package tech.konnek.fastcrap.modules.reports.internal.xml;

import java.util.stream.DoubleStream;

/** One bar of crap4j's histogram: the methods whose CRAP is at least {@code lower} and below {@code upper}. */
enum Bucket {
    ONE("one", 0, 2),
    TWO("two", 2, 4),
    FOUR("four", 4, 8),
    EIGHT("eight", 8, 16),
    SIXTEEN("sixteen", 16, 32),
    THIRTYTWO("thirtytwo", 32, 64),
    SIXTYFOUR("sixtyfour", 64, 128),
    ONE28("one28", 128, 256),
    TWO56("two56", 256, Double.POSITIVE_INFINITY);

    private final String placeName;

    private final double lower;

    private final double upper;

    Bucket(String placeName, double lower, double upper) {
        this.placeName = placeName;
        this.lower = lower;
        this.upper = upper;
    }

    String place() {
        return placeName;
    }

    int count(double... crap) {
        return (int) DoubleStream.of(crap).filter(value -> value >= lower && value < upper).count();
    }
}
