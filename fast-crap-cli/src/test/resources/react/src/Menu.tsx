import { Fragment, useState } from 'react';

export type Item = { id: number; label: string };

export function Menu({ items, title }: { items: Item[]; title?: string }) {
  const [open, setOpen] = useState(false);
  const [picked, setPicked] = useState<Item | null>(null);
  return (
    <Fragment>
      {title ? <h2>{title}</h2> : null}
      <button onClick={() =>
        open && setOpen(false)
      }>{open ? 'Close' : 'Open'}</button>
      {open && (
        <ul>
          {items.map((item) => <li key={item.id}>{item.label}</li>)}
        </ul>
      )}
      {picked && <p onClick={() =>
        picked && setPicked(null)
      }>{picked.label}</p>}
    </Fragment>
  );
}
