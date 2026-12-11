export function formatPrice(price) {
  if (price == null) {
    return 'n/a';
  }
  return price.toFixed(2);
}

export const clamp = (value, low, high) => Math.min(high, Math.max(low, value));
