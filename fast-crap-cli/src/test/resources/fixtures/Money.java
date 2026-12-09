package com.example;

public record Money(int cents) {

    public static Money zero() {
        return new Money(0);
    }
}
