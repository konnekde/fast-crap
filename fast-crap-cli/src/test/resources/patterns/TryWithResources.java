package com.example;

public final class TryWithResources {

    private TryWithResources() {
    }

    public static int oneResource(java.io.StringReader reader) throws java.io.IOException {
        try (java.io.StringReader in = reader) {
            return in.read();
        }
    }

    public static int twoResources(java.io.StringReader first, java.io.StringReader second)
            throws java.io.IOException {
        try (java.io.StringReader a = first; java.io.StringReader b = second) {
            return a.read() + b.read();
        }
    }
}
