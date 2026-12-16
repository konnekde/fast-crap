import { cleanup, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';
import { Badges } from '../src/Badges';

afterEach(cleanup);

describe('Badges', () => {
  it('shows a badge per name', () => {
    render(<Badges names={['new', 'sale']} />);
    expect(screen.getByText('sale')).toBeTruthy();
  });
});
