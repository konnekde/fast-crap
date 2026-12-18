package tech.konnek.fastcrap.modules.cli.internal;

import tech.konnek.fastcrap.modules.scoring.*;

import java.util.*;

class InMemoryCrapScoring implements CrapScoring {

    @FunctionalInterface
    interface Outcome {

        ScoringResult get() throws InvalidInput;
    }

    static Outcome refusing(InvalidInput refusal) {
        return () -> {
            throw refusal;
        };
    }

    static Outcome crashing(RuntimeException failure) {
        return () -> {
            throw failure;
        };
    }

    private final Outcome outcome;

    private final List<ScoringRequest> received = new ArrayList<>();

    InMemoryCrapScoring(ScoringResult result) {
        this(() -> result);
    }

    InMemoryCrapScoring(Outcome outcome) {
        this.outcome = outcome;
    }

    List<ScoringRequest> requests() {
        return received;
    }

    @Override
    public ScoringResult score(ScoringRequest request) throws InvalidInput {
        received.add(request);
        return outcome.get();
    }
}
