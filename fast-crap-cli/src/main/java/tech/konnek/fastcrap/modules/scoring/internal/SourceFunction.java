package tech.konnek.fastcrap.modules.scoring.internal;

public record SourceFunction(String container, String name, String displayName, Position start, Position end,
                             int complexity, String file) {
}
