import { beforeEach, describe, expect, it } from 'vitest';
import React from 'react';
import { MemoryRouter } from 'react-router';
import { render, screen } from '@testing-library/react';
import { TranslatorContext } from 'react-jhipster';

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

  it('no longer renders the service navigation', () => {
    const { container } = renderFooter();
    expect(container.querySelector('nav')).toBeNull();
  });

  it('renders the legal line in the footer right group', () => {
    const { container } = renderFooter();
    const right = container.querySelector('.site-footer-right');
    const legal = container.querySelector('.site-footer-legal');
    expect(legal).not.toBeNull();
    expect(right?.contains(legal)).toBe(true);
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
