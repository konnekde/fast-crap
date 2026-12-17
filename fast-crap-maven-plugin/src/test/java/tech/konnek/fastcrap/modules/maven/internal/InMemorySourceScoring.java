package tech.konnek.fastcrap.modules.maven.internal;

import tech.konnek.fastcrap.modules.scoring.*;

import java.util.*;

/** A source scoring that answers one fixed result or refusal and keeps the requests it was given. */
final class InMemorySourceScoring implements SourceScoring {

    private final ScoringResult result;

    private final InvalidInput refusal;

    private final List<SourceScoringRequest> received = new ArrayList<>();

    InMemorySourceScoring(ScoringResult result) {
        this.result = result;
        this.refusal = null;
    }

    InMemorySourceScoring(InvalidInput refusal) {
        this.result = null;
        this.refusal = refusal;
    }

    List<SourceScoringRequest> requests() {
        return received;
    }

    @Override
    public ScoringResult score(SourceScoringRequest request) throws InvalidInput {
        received.add(request);
        if (refusal != null) {
            throw refusal;
        }
        return result;
    }
}
