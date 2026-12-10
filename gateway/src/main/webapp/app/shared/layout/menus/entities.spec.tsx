import { beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';

import { render, screen } from '@testing-library/react';

import { loadRemote } from '@module-federation/runtime';

import { getActiveService } from './active-service';
import { EntitiesMenu } from './entities';

vi.mock('@module-federation/runtime', () => ({
  loadRemote: vi.fn(),
}));

vi.mock('app/entities/menu', () => ({
  default: () => <div>gateway-entities</div>,
}));

const renderMenu = (path: string) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <EntitiesMenu activeService={getActiveService(path)} />
    </MemoryRouter>,
  );

describe('EntitiesMenu', () => {
  beforeEach(() => {
    vi.mocked(loadRemote).mockImplementation((request: string) =>
      Promise.resolve({ default: () => <div>{`${request.split('/')[0]}-entities`}</div> }),
    );
  });

  it('renders only the payments entities on /payments', async () => {
    renderMenu('/payments');

    expect(await screen.findByText('payments-entities')).toBeTruthy();
    expect(screen.queryByText('blog-entities')).toBeNull();
    expect(screen.queryByText('store-entities')).toBeNull();
    expect(screen.queryByText('orders-entities')).toBeNull();
    expect(screen.queryByText('gateway-entities')).toBeNull();
  });

  it('renders only the blog entities on /blog/post/5', async () => {
    renderMenu('/blog/post/5');

    expect(await screen.findByText('blog-entities')).toBeTruthy();
    expect(screen.queryByText('payments-entities')).toBeNull();
  });

  it('renders the gateway entities plus every remote menu on /', async () => {
    renderMenu('/');

    expect(await screen.findByText('gateway-entities')).toBeTruthy();
    expect(await screen.findByText('blog-entities')).toBeTruthy();
    expect(await screen.findByText('store-entities')).toBeTruthy();
    expect(await screen.findByText('orders-entities')).toBeTruthy();
    expect(await screen.findByText('payments-entities')).toBeTruthy();
  });
});
