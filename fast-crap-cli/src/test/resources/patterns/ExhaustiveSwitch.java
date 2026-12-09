package com.example;

public final class ExhaustiveSwitch {

    public enum Color {
        RED, GREEN, BLUE
    }

    private ExhaustiveSwitch() {
    }

    public static int exhaustiveEnumSwitch(Color color) {
        return switch (color) {
            case RED -> 1;
            case GREEN -> 2;
            case BLUE -> 3;
        };
    }
}
