type P<T> = { items: T[]; show: (item: T) => string };

export const List = <T,>(p: P<T>) => (
  <ul>
    {p.items.map((item) => <li key={p.show(item)}>{p.show(item)}</li>)}
  </ul>
);
