package tech.konnek.fastcrap.modules.scoring.internal;

final class Crap {

    private static final double UNCOVERED_EXPONENT = 3;

    private Crap() {
    }

    static double score(int complexity, double coverage) {
        return Math.pow(complexity, 2) * Math.pow(1 - coverage, UNCOVERED_EXPONENT) + complexity;
    }

    static double load(int complexity, double coverage, double threshold) {
        if (score(complexity, coverage) > threshold) {
            return complexity * (1 - coverage) + complexity / threshold;
        }
        return 0;
    }
}
