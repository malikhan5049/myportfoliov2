import React from 'react';

import { Link, MemoryRouter } from 'react-router';

import { render, cleanup, fireEvent, screen } from '@testing-library/react';
import { afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';

import { GATEWAY_MANIFEST_HREF, MFG_MANIFEST_HREF } from './manifests';

import RouteManifest from './RouteManifest';

const manifestLink = () => document.head.querySelector('link[rel="manifest"]');

describe('RouteManifest', () => {
  beforeAll(() => {
    window.history.replaceState(null, '');
  });

  beforeEach(() => {
    document.head.innerHTML = `<link rel="manifest" href="${GATEWAY_MANIFEST_HREF}" />`;
  });

  afterEach(() => {
    cleanup();
    document.head.innerHTML = '';
  });

  const renderAt = (initialEntry: string, linkTo?: string) =>
    render(
      <MemoryRouter initialEntries={[initialEntry]}>
        <RouteManifest />
        {linkTo ? <Link to={linkTo}>navigate-to</Link> : null}
      </MemoryRouter>,
    );

  it('sets the mfg manifest for an initial /mfg route', () => {
    renderAt('/mfg');

    expect(manifestLink()?.getAttribute('href')).toBe(MFG_MANIFEST_HREF);
  });

  it('syncs the manifest link across client-side navigation without a reload', () => {
    render(
      <MemoryRouter initialEntries={['/']}>
        <RouteManifest />
        <Link to="/mfg">to-mfg</Link>
        <Link to="/blog">to-blog</Link>
      </MemoryRouter>,
    );
    expect(manifestLink()?.getAttribute('href')).toBe(GATEWAY_MANIFEST_HREF);

    fireEvent.click(screen.getByText('to-mfg'));
    expect(manifestLink()?.getAttribute('href')).toBe(MFG_MANIFEST_HREF);

    fireEvent.click(screen.getByText('to-blog'));
    expect(manifestLink()?.getAttribute('href')).toBe(GATEWAY_MANIFEST_HREF);
  });

  it('does not throw when no manifest link is present', () => {
    document.head.innerHTML = '';

    expect(() => renderAt('/mfg')).not.toThrow();
  });
});
