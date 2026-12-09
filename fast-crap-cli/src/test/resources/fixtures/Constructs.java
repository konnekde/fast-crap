package com.example;

import java.util.function.IntUnaryOperator;

public final class Constructs {

    private Constructs() {
    }

    public static int straightLine(int a) {
        return a + 1;
    }

    public static int oneIf(int a) {
        int r = 0;
        if (a == 1) {
            r = 1;
        }
        return r;
    }

    public static int ifElseIf(int a) {
        int r = 0;
        if (a == 1) {
            r = 1;
        } else if (a == 2) {
            r = 2;
        }
        return r;
    }

    public static int andCondition(boolean a, boolean b) {
        if (a && b) {
            return 1;
        }
        return 0;
    }

    public static int orCondition(boolean a, boolean b) {
        if (a || b) {
            return 1;
        }
        return 0;
    }

    public static int ternary(int a) {
        return a > 0 ? 1 : 2;
    }

    public static int forLoop(int n) {
        int r = 0;
        for (int i = 0; i < n; i++) {
            r += i;
        }
        return r;
    }

    public static int whileLoop(int n) {
        int r = 0;
        while (r < n) {
            r++;
        }
        return r;
    }

    public static int doWhileLoop(int n) {
        int r = 0;
        do {
            r++;
        } while (r < n);
        return r;
    }

    public static int tryWithOneCatch(int a) {
        try {
            return 10 / a;
        } catch (ArithmeticException e) {
            return 0;
        }
    }

    public static int classicSwitchWithDefault(int a) {
        switch (a) {
            case 1:
                return 10;
            case 2:
                return 20;
            case 3:
                return 30;
            default:
                return 0;
        }
    }

    public static int classicSwitchWithoutDefault(int a) {
        int r = 0;
        switch (a) {
            case 1:
                r = 10;
                break;
            case 2:
                r = 20;
                break;
            case 3:
                r = 30;
                break;
        }
        return r;
    }

    public static int arrowSwitchWithGroupedLabels(int a) {
        return switch (a) {
            case 1, 2 -> 10;
            case 3 -> 30;
            default -> 0;
        };
    }

    public static int patternSwitch(Object o) {
        return switch (o) {
            case String s -> 1;
            case Integer i -> 2;
            case Long l -> 3;
            default -> 0;
        };
    }

    public static int patternSwitchWithGuard(Object o) {
        return switch (o) {
            case String s when s.isEmpty() -> 1;
            case Integer i -> 2;
            case Long l -> 3;
            default -> 0;
        };
    }

    public static int instanceofPattern(Object o) {
        if (o instanceof String s) {
            return s.length();
        }
        return 0;
    }

    public static IntUnaryOperator lambdaHost() {
        return a -> {
            if (a > 0) {
                return 1;
            }
            return 0;
        };
    }
}
