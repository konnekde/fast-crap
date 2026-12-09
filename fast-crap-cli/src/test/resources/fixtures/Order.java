package com.example;

import java.util.List;

public final class Order {

    public static int price(List<Item> items) {
        return items.stream().mapToInt(item -> item.cents()).sum();
    }
}
