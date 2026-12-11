import { formatPrice } from './format.js';

export class Cart {
  constructor(items = []) {
    this.items = items;
  }

  get count() {
    return this.items.length;
  }

  total(discount) {
    const sum = this.items.reduce((acc, item) => acc + item.price * item.qty, 0);
    const taxes = this.items.map((item) => item?.tax ?? 0).filter((tax) => tax > 0);
    if (discount && discount.percent > 0) {
      return sum * (1 - discount.percent / 100) + taxes.length;
    }
    return sum;
  }

  describe(kind) {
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
