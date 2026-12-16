export function formatPrice(price: number | null): string {
  if (price == null) {
    return 'n/a';
  }
  return price.toFixed(2);
}
