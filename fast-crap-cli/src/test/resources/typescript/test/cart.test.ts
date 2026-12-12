import { describe, expect, it } from 'vitest';
import { Cart } from '../src/cart.js';
import { formatPrice } from '../src/format.js';
import { Circle, first } from '../src/shape.js';

describe('Cart', () => {
  it('adds up the items', () => {
    const cart = new Cart([{ price: 2, qty: 3, tax: 1 }, { price: 1, qty: 1 }]);
    cart.add(1, 2);
    expect(cart.total()).toBe(9);
    expect(cart.count).toBe(3);
  });

  it('formats a price', () => {
    expect(formatPrice(1)).toBe('1.00');
  });

  it('describes a circle', () => {
    expect(first([new Circle(1)])?.describe()).toBe('Circle with area 3.1');
  });
});
