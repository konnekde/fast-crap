import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { List } from '../src/List';
import { Menu } from '../src/Menu';

afterEach(cleanup);

describe('Menu', () => {
  it('shows its title and a closed button', () => {
    render(<Menu items={[{ id: 1, label: 'Home' }]} title="Pages" />);
    expect(screen.getByText('Pages')).toBeTruthy();
    expect(screen.getByText('Open')).toBeTruthy();
  });
});

describe('List', () => {
  it('shows its items', () => {
    render(<List items={[1, 2]} show={(n) => `item ${n}`} />);
    expect(screen.getByText('item 2')).toBeTruthy();
  });
});
