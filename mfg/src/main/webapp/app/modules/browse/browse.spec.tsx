import React from 'react';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { describe, expect, it } from 'vitest';

import BrowsePage from './browse';

const renderBrowseAt = (path: string) =>
  render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/browse/*" element={<BrowsePage />} />
      </Routes>
    </MemoryRouter>,
  );

describe('BrowsePage', () => {
  it('renders the browse shell at /browse without authentication', () => {
    renderBrowseAt('/browse');
    expect(screen.getByTestId('browse-page')).toBeTruthy();
    expect(screen.getByTestId('browse-results')).toBeTruthy();
  });

  it('renders the offer detail shell at /browse/offers/:id without authentication', () => {
    renderBrowseAt('/browse/offers/42');
    expect(screen.getByTestId('browse-page')).toBeTruthy();
    expect(screen.getByTestId('browse-offer-detail')).toBeTruthy();
  });
});
