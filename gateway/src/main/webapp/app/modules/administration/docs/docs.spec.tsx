import { describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';

import { render } from '@testing-library/react';

import DocsPage from './docs';

const iframeSrc = (entry: string) => {
  const { container } = render(
    <MemoryRouter initialEntries={[entry]}>
      <DocsPage />
    </MemoryRouter>,
  );
  return container.querySelector('iframe')?.getAttribute('src');
};

describe('DocsPage', () => {
  it('keeps the shared Swagger page without a service parameter', () => {
    expect(iframeSrc('/admin/docs')).toBe('../swagger-ui/index.html');
  });

  it('forwards a known service to the Swagger page', () => {
    expect(iframeSrc('/admin/docs?service=store')).toBe('../swagger-ui/index.html?service=store');
  });

  it('ignores an unknown service value', () => {
    expect(iframeSrc('/admin/docs?service=consul')).toBe('../swagger-ui/index.html');
    expect(iframeSrc('/admin/docs?service=gateway')).toBe('../swagger-ui/index.html');
  });
});
