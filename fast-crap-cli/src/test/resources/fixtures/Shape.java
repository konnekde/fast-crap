package com.example;

public abstract class Shape implements Comparable<Shape> {

    public abstract double area();

    public native void nativeCall();

    @Override
    public int compareTo(Shape other) {
        return 0;
    }
}
