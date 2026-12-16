package com.example;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GreeterTest {

    @Test
    void says_hello() {
        assertEquals("hello", new Greeter().hello());
    }
}
