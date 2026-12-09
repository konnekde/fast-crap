package tech.konnek.fastcrap.modules.scoring;

public interface CrapScoring {

    ScoringResult score(ScoringRequest request) throws InvalidInput;
}
