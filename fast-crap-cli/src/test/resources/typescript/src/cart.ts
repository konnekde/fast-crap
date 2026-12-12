import { formatPrice } from './format.js';

export interface Item {
  price: number;
  qty: number;
  tax?: number;
}

function log(_target: object, _key: string, descriptor: PropertyDescriptor): PropertyDescriptor {
  return descriptor;
}

export class Cart {
  onClick = (): number => this.items.length;

  constructor(
    private readonly items: Item[] = [],
    public label = 'cart',
  ) {}

  get count(): number {
    return this.items.length;
  }

  add(item: Item): void;
  add(price: number, qty: number): void;
  add(first: Item | number, qty = 1): void {
    this.items.push(typeof first === 'number' ? { price: first, qty } : first);
  }

  total(discount?: { percent: number }): number {
    type Taxed = Item & { tax: number };
    const sum = this.items.reduce((acc, item) => acc + item.price * item.qty, 0);
    const taxes = this.items.map((item): number => item?.tax ?? 0).filter((tax) => tax > 0);
    if (discount && discount.percent > 0) {
      return sum * (1 - discount.percent / 100) + taxes.length;
    }
    return sum;
  }

  @log
  describe<K extends 'short' | 'long' = 'short'>(kind: K): string {
    switch (kind) {
      case 'short':
        return `${this.count} items`;
      case 'long':
        return `${this.count} items worth ${formatPrice(this.total())}`;
      default:
        return '';
    }
  }
}
