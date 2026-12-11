package tech.konnek.fastcrap.modules.scoring;

public interface SourceScoring {

    ScoringResult score(SourceScoringRequest request) throws InvalidInput;
}
