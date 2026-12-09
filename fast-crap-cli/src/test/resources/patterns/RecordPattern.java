package com.example;

public final class RecordPattern {

    public record Point(int x, int y) {
    }

    private RecordPattern() {
    }

    public static int recordPattern(Object o) {
        return switch (o) {
            case Point(int x, int y) -> x + y;
            case String s -> 1;
            default -> 0;
        };
    }
}
