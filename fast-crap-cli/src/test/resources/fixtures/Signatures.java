package com.example;

public final class Signatures {

    public static final class Line {
    }

    private Signatures() {
    }

    public static double price(Cart cart, int quantity) {
        return quantity;
    }

    public static void noArguments() {
    }

    public static void arrayArgument(String[] names) {
    }

    public static void primitiveArguments(long id, boolean flag) {
    }

    public static void nestedArgument(Line line) {
    }
}
