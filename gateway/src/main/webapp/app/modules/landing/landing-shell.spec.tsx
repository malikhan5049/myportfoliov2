import React from 'react';
import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router';

import { AppShell } from './landing-shell';

const renderAt = (path: string) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <AppShell>
        <div data-testid="shell-child">child</div>
      </AppShell>
    </MemoryRouter>,
  );

describe('AppShell', () => {
  it('renders the landing container without the jh-card wrapper at /', () => {
    const { container } = renderAt('/');

    expect(container.querySelector('.landing-root')).not.toBeNull();
    expect(container.querySelector('.jh-card')).toBeNull();
    expect(screen.getByTestId('shell-child')).toBeTruthy();
  });

  it('renders children inside the jh-card wrapper on other routes', () => {
    const { container } = renderAt('/admin');

    expect(container.querySelector('.jh-card')).not.toBeNull();
    expect(container.querySelector('.landing-root')).toBeNull();
    expect(screen.getByTestId('shell-child')).toBeTruthy();
  });
});
