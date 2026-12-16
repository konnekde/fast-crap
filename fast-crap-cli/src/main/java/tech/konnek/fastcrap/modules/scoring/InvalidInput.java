package tech.konnek.fastcrap.modules.scoring;

import java.util.List;

public final class InvalidInput extends Exception {

    private static final long serialVersionUID = 1L;

    private final String[] warnings;

    public InvalidInput(String userMessage) {
        this(userMessage, List.of());
    }

    public InvalidInput(String userMessage, List<String> warnings) {
        super(userMessage);
        this.warnings = warnings.toArray(String[]::new);
    }

    public List<String> warnings() {
        return List.of(warnings);
    }
}
