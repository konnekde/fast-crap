package com.example;

public final class FinallyCopies {

    private FinallyCopies() {
    }

    public static void finallyCopies(boolean x) {
        try {
            work();
        } finally {
            if (x) {
                cleanUp();
            }
        }
    }

    private static void work() {
    }

    private static void cleanUp() {
    }
}
