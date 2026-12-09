package com.example;

public final class AssertCheck {

    private AssertCheck() {
    }

    public static int assertPositive(int x) {
        assert x > 0;
        return x;
    }
}
