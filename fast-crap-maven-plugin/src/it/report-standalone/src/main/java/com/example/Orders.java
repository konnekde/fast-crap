package com.example;

public class Orders {

    public int price(int quantity) {
        int price = 0;
        if (quantity > 1) {
            price += 1;
        }
        if (quantity > 2) {
            price += 2;
        }
        if (quantity > 3) {
            price += 3;
        }
        if (quantity > 4) {
            price += 4;
        }
        if (quantity > 5) {
            price += 5;
        }
        return price;
    }
}
