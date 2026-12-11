import { describe, expect, it } from 'vitest';
import { Cart } from '../src/cart.js';
import { formatPrice } from '../src/format.js';

describe('Cart', () => {
  it('adds up the items', () => {
    const cart = new Cart([{ price: 2, qty: 3, tax: 1 }, { price: 1, qty: 1 }]);
    expect(cart.total()).toBe(7);
  });

  it('applies a discount', () => {
    const cart = new Cart([{ price: 10, qty: 1 }]);
    expect(cart.total({ percent: 50 })).toBe(5);
  });

  it('formats a price', () => {
    expect(formatPrice(1)).toBe('1.00');
  });
});
