package tech.konnek.fastcrap.modules.scoring;

public record Summary(int methods, int aboveThreshold, double highest, double crapLoad,
                      double percentAboveThreshold, double threshold, CoverageKind coverage) {
}
