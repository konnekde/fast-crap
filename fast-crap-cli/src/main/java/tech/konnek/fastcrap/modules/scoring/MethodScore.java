package tech.konnek.fastcrap.modules.scoring;

public record MethodScore(MethodId id, int complexity, double coverage, double crap, double crapLoad,
                          boolean aboveThreshold) {

    public MethodScore {
        if (coverage < 0 || coverage > 1) {
            throw new IllegalArgumentException("coverage is a ratio between 0 and 1, got " + coverage);
        }
    }
}
