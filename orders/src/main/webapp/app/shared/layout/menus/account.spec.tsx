import { describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';

import { render, waitFor } from '@testing-library/react';

import { AccountMenu } from './account';

describe('AccountMenu', () => {
  const renderAccountMenu = async () => {
    const { container } = render(
      <MemoryRouter>
        <AccountMenu />
      </MemoryRouter>,
    );
    await waitFor(() => expect(container.querySelector('.dropdown-menu')).not.toBeNull());
    return container.innerHTML;
  };

  it('should render a sign in item', async () => {
    const html = await renderAccountMenu();

    expect(html).toContain('login-item');
  });

  it('should render no sign out item', async () => {
    const html = await renderAccountMenu();

    expect(html).not.toContain('/logout');
  });
});
