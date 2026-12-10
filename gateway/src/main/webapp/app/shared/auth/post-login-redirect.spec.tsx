import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';

import { cleanup, render, waitFor } from '@testing-library/react';

import { REDIRECT_URL } from 'app/shared/util/url-utils';

import { PostLoginRedirect } from './post-login-redirect';

const renderAt = (path = '/') =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route
          path="/"
          element={
            <>
              <PostLoginRedirect />
              <div>home landing</div>
            </>
          }
        />
        <Route path="/blog" element={<div>blog landing</div>} />
      </Routes>
    </MemoryRouter>,
  );

describe('post-login-redirect', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  afterEach(() => {
    cleanup();
    localStorage.clear();
  });

  it('redirects to the stored target and clears it', async () => {
    localStorage.setItem(REDIRECT_URL, '/blog');

    const { container } = renderAt('/');

    await waitFor(() => expect(container.textContent).toContain('blog landing'));
    expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
  });

  it('clears the key without navigating when the target is the current page', () => {
    localStorage.setItem(REDIRECT_URL, '/');

    const { container } = renderAt('/');

    expect(container.textContent).toContain('home landing');
    expect(container.textContent).not.toContain('blog landing');
    expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
  });

  it('does nothing when there is no stored target', () => {
    const { container } = renderAt('/');

    expect(container.textContent).toContain('home landing');
    expect(container.textContent).not.toContain('blog landing');
    expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
  });

  it.each(['http://evil.example/x', '//evil.example'])('ignores and clears the unsafe target %s', target => {
    localStorage.setItem(REDIRECT_URL, target);

    const { container } = renderAt('/');

    expect(container.textContent).toContain('home landing');
    expect(container.textContent).not.toContain('blog landing');
    expect(localStorage.getItem(REDIRECT_URL)).toBeNull();
  });
});
