import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';

import { cleanup, render, waitFor } from '@testing-library/react';

import { POST_LOGIN_TARGET_KEY } from 'app/shared/auth/post-login-target';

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
        <Route path="/payments" element={<div>payments landing</div>} />
      </Routes>
    </MemoryRouter>,
  );

describe('post-login-redirect', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  afterEach(() => {
    cleanup();
    sessionStorage.clear();
  });

  it('redirects to a stored microfrontend target and clears it', async () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/payments');

    const { container } = renderAt('/');

    await waitFor(() => expect(container.textContent).toContain('payments landing'));
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('redirects to the stored target and clears it', async () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/blog');

    const { container } = renderAt('/');

    await waitFor(() => expect(container.textContent).toContain('blog landing'));
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('clears the key without navigating when the target is the current page', () => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, '/');

    const { container } = renderAt('/');

    expect(container.textContent).toContain('home landing');
    expect(container.textContent).not.toContain('blog landing');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it('does nothing when there is no stored target', () => {
    const { container } = renderAt('/');

    expect(container.textContent).toContain('home landing');
    expect(container.textContent).not.toContain('blog landing');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });

  it.each(['http://evil.example/x', '//evil.example'])('ignores and clears the unsafe target %s', target => {
    sessionStorage.setItem(POST_LOGIN_TARGET_KEY, target);

    const { container } = renderAt('/');

    expect(container.textContent).toContain('home landing');
    expect(container.textContent).not.toContain('blog landing');
    expect(sessionStorage.getItem(POST_LOGIN_TARGET_KEY)).toBeNull();
  });
});
