import { beforeEach, describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';
import { render, screen } from '@testing-library/react';
import { TranslatorContext } from 'react-jhipster';

import { MICROSERVICE_ROUTES } from 'app/shared/layout/menus/active-service';
import globalI18n from '../../../../i18n/en/global.json';

import Footer from './footer';

const footerCopy = (globalI18n as any).gatewayApp.footer;

const renderFooter = () =>
  render(
    <MemoryRouter initialEntries={['/']}>
      <Footer />
    </MemoryRouter>,
  );

describe('Footer', () => {
  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', globalI18n);
  });

  it('renders the footer landmark', () => {
    renderFooter();
    expect(screen.getByRole('contentinfo')).not.toBeNull();
  });

  it('shows the owner name, the tagline and a brand link to the gateway root', () => {
    const { container } = renderFooter();
    expect(screen.getByText(footerCopy.brand.name)).not.toBeNull();
    expect(screen.getByText(footerCopy.brand.tagline)).not.toBeNull();
    expect(container.querySelector('a.site-footer-logo')?.getAttribute('href')).toBe('/');
  });

  it('generates one link per microfrontend service from MICROSERVICE_ROUTES', () => {
    const { container } = renderFooter();
    const hrefs = Array.from(container.querySelectorAll('nav.site-footer-nav a')).map(a => a.getAttribute('href'));
    expect(hrefs).toEqual(['/', ...MICROSERVICE_ROUTES.map(service => `/${service}`)]);
  });

  it('labels the service links with the shared service names', () => {
    renderFooter();
    for (const service of MICROSERVICE_ROUTES) {
      expect(screen.getByRole('link', { name: (globalI18n as any).global.service[service] })).not.toBeNull();
    }
  });

  it('labels the navigation landmark', () => {
    renderFooter();
    expect(screen.getByRole('navigation', { name: footerCopy.nav.label })).not.toBeNull();
  });

  it('renders the legal line in the same column as the nav', () => {
    const { container } = renderFooter();
    const nav = container.querySelector('nav.site-footer-nav');
    const legal = container.querySelector('.site-footer-legal');
    expect(legal).not.toBeNull();
    expect(nav?.parentElement?.contains(legal)).toBe(true);
    expect(container.querySelector('footer > .site-footer-legal')).toBeNull();
  });

  it('renders the copyright with the current year', () => {
    renderFooter();
    expect(screen.getByText(new RegExp(`© ${new Date().getFullYear()} ${footerCopy.brand.name}`))).not.toBeNull();
    expect(screen.getByText(footerCopy.legal.rights)).not.toBeNull();
  });

  it('keeps its copy when a microfrontend registers the legacy flat footer key last', () => {
    TranslatorContext.registerTranslations('en', { footer: 'This is your footer' });
    renderFooter();
    expect(screen.getByText(footerCopy.brand.name)).not.toBeNull();
  });
});
