import { describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';

import { render } from '@testing-library/react';

import { AdminMenu, AdminMenuScope } from './admin';
import { MicroserviceName } from './active-service';

const renderMenu = (scope?: AdminMenuScope, showOpenAPI = true, service?: MicroserviceName) =>
  render(
    <MemoryRouter>
      <AdminMenu showOpenAPI={showOpenAPI} scope={scope} service={service} />
    </MemoryRouter>,
  );

describe('AdminMenu', () => {
  it('lists the full gateway administration menu by default', () => {
    const { container } = renderMenu();

    expect(container.querySelector('a[href="/authority"]')).not.toBeNull();
    expect(container.querySelector('a[href="/admin/gateway"]')).not.toBeNull();
    expect(container.querySelector('a[href="/admin/metrics"]')).not.toBeNull();
    expect(container.querySelector('a[href="/admin/docs"]')).not.toBeNull();
  });

  it('only lists the service admin item when scoped to a microfrontend', () => {
    const { container } = renderMenu('service');

    expect(container.querySelector('a[href="/admin/docs"]')).not.toBeNull();
    expect(container.querySelector('a[href="/authority"]')).toBeNull();
    expect(container.querySelector('a[href="/admin/gateway"]')).toBeNull();
    expect(container.querySelector('a[href="/admin/metrics"]')).toBeNull();
    expect(container.querySelector('a[href="/admin/health"]')).toBeNull();
    expect(container.querySelector('a[href="/admin/configuration"]')).toBeNull();
    expect(container.querySelector('a[href="/admin/logs"]')).toBeNull();
  });

  it('hides the service admin item when OpenAPI is disabled', () => {
    const { container } = renderMenu('service', false);

    expect(container.querySelector('a[href="/admin/docs"]')).toBeNull();
  });

  it('links service scope to the scoped docs page', () => {
    const { container } = renderMenu('service', true, 'store');

    expect(container.querySelector('a[href="/admin/docs?service=store"]')).not.toBeNull();
    expect(container.querySelector('a[href="/admin/docs"]')).toBeNull();
  });

  it('keeps the gateway docs link on gateway scope even when a service name is passed', () => {
    const { container } = renderMenu('gateway', true, 'store');

    expect(container.querySelector('a[href="/admin/docs"]')).not.toBeNull();
    expect(container.querySelector('a[href="/admin/docs?service=store"]')).toBeNull();
  });

  it('keeps the gateway docs link when service scope has no service name', () => {
    const { container } = renderMenu('service');

    expect(container.querySelector('a[href="/admin/docs"]')).not.toBeNull();
  });
});
