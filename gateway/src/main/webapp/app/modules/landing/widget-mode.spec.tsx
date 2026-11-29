import React, { useState } from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import { TranslatorContext } from 'react-jhipster';
import { ToastContainer } from 'react-toastify';

import type { IAppCard } from 'app/shared/model/app-card.model';

vi.mock('react-infinite-scroll-component', () => ({
  default: ({ children }: { children: React.ReactNode }) => <div data-testid="infinite-scroll">{children}</div>,
}));

import { WidgetBoard } from './widget-mode';
import type { WidgetKind, WidgetPlacement, WidgetRailState } from './widget-rail';

const translations = {
  'landing.card.open': 'Open service',
  'landing.card.internal': 'Internal',
  'landing.card.tags': 'Tags',
  'landing.widget.toolbarPrompt': 'Pick a card to put a widget in its place',
  'landing.widget.hide': 'Hide widgets',
  'landing.widget.done': 'Done',
  'landing.widget.remove': 'Remove widget',
  'landing.widget.removed': 'Widget removed',
  'landing.widget.undo': 'Undo',
  'landing.widget.settings': 'Widget options',
  'landing.widget.pickCard': "Choose this card's place for a widget",
  'landing.widget.loading': 'Loading widget...',
  'landing.widget.moveStart': 'Move to start',
  'landing.widget.moveLeft': 'Move left',
  'landing.widget.moveRight': 'Move right',
  'landing.widget.moveEnd': 'Move to end',
  'landing.widget.size': 'Size',
  'landing.widget.sizeSmall': 'Small',
  'landing.widget.sizeTall': 'Tall',
  'landing.widget.sizeWide': 'Wide',
  'landing.widget.kinds.recentlyAdded': 'Recently added',
  'landing.widget.kinds.bookmarks': 'Bookmarks',
  'landing.widget.kinds.quickLinks': 'Quick links',
  'landing.widget.kinds.gettingStarted': 'Getting started',
  'landing.widget.descriptions.recentlyAdded': 'The newest services in the catalog',
  'landing.widget.descriptions.bookmarks': 'Services you bookmarked',
  'landing.widget.descriptions.quickLinks': 'Your own saved links',
  'landing.widget.descriptions.gettingStarted': 'Start with the internal apps',
  'landing.widget.gallery.title': 'Add a widget',
  'landing.widget.gallery.subtitle': 'Takes the place of the card you picked',
  'landing.widget.gallery.you': 'You',
  'landing.widget.gallery.tools': 'Tools',
  'landing.widget.gallery.gateway': 'Gateway',
  'landing.widget.gallery.addWidget': 'Add widget',
  'landing.widget.gallery.addAnother': 'Add another',
  'landing.widget.gallery.close': 'Close',
  'landing.widget.quickLinks.empty': 'No quick links yet',
  'landing.widget.quickLinks.titlePlaceholder': 'Label',
  'landing.widget.quickLinks.urlPlaceholder': 'https://example.com',
  'landing.widget.quickLinks.add': 'Add link',
  'landing.widget.quickLinks.invalid': 'Enter an absolute http(s) URL',
  'landing.widget.gettingStarted.blog': 'Read the blog',
  'landing.widget.gettingStarted.store': 'Browse the store',
  'landing.widget.gettingStarted.admin': 'Open administration',
  'landing.widget.recentlyAddedEmpty': 'No services yet',
  'landing.widget.bookmarksEmpty': 'No bookmarks yet',
};

const card: IAppCard = {
  id: 1,
  title: 'Service 1',
  classification: 'Productivity',
  internal: true,
  targetUrl: '/service-1',
  addedDate: '2026-01-01T00:00:00Z',
};

const placement = (id: string, kind: WidgetKind, slot: number): WidgetPlacement => ({ id, kind, size: 'small', slot });

const oneWidgetRail = (): WidgetRailState => ({ version: 1, widgets: [placement('w1', 'quickLinks', 0)] });

function Harness({ initialRail = oneWidgetRail(), initialEditing = true }: { initialRail?: WidgetRailState; initialEditing?: boolean }) {
  const [rail, setRail] = useState(initialRail);
  const [editing, setEditing] = useState(initialEditing);

  return (
    <MemoryRouter>
      <WidgetBoard
        cards={[card]}
        hasMore={false}
        loadMore={() => {}}
        rail={rail}
        isEditing={editing}
        onRailChange={setRail}
        onEditingChange={setEditing}
      />
      <ToastContainer />
    </MemoryRouter>
  );
}

const widgetCells = () => document.querySelectorAll('[data-cy="landingWidget"]').length;

describe('WidgetBoard customize mode', () => {
  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);
    window.localStorage.clear();
  });

  it('makes the widget body inert and shows the customize toolbar', () => {
    render(<Harness />);

    const body = document.querySelector('[data-cy="landingWidgetBody"]');
    expect(body).not.toBeNull();
    expect(body?.hasAttribute('inert')).toBe(true);

    expect(screen.getByText('Pick a card to put a widget in its place')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Hide widgets' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Done' })).toBeTruthy();
  });

  it('does not make the widget body inert or show the toolbar outside customize mode', () => {
    render(<Harness initialEditing={false} />);

    expect(document.querySelector('[data-cy="landingWidgetBody"]')?.hasAttribute('inert')).toBe(false);
    expect(screen.queryByText('Pick a card to put a widget in its place')).toBeNull();
  });

  it('opens the gallery from a card and exits customize mode after adding a widget', async () => {
    render(<Harness />);
    expect(widgetCells()).toBe(1);

    fireEvent.click(screen.getByRole('link', { name: 'Service 1' }));

    expect(await screen.findByRole('dialog', { name: 'Add a widget' })).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Add another' }));

    await waitFor(() => expect(widgetCells()).toBe(2));
    expect(screen.getByRole('dialog', { name: 'Add a widget' })).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Add widget' }));

    await waitFor(() => expect(screen.queryByText('Pick a card to put a widget in its place')).toBeNull());
    expect(screen.queryByRole('dialog', { name: 'Add a widget' })).toBeNull();
    expect(widgetCells()).toBe(3);
  });

  it('moves a widget with the widget menu', async () => {
    render(<Harness />);
    expect(document.querySelector('[data-cy="landingWidget"]')?.getAttribute('data-slot')).toBe('0');

    fireEvent.click(screen.getByRole('button', { name: 'Widget options' }));
    fireEvent.click(await screen.findByRole('menuitem', { name: 'Move to end' }));

    await waitFor(() => expect(document.querySelector('[data-cy="landingWidget"]')?.getAttribute('data-slot')).toBe('1'));
  });

  it('removes a widget and offers an undo toast', async () => {
    render(<Harness />);
    expect(widgetCells()).toBe(1);

    fireEvent.click(screen.getByRole('button', { name: 'Remove widget' }));

    await waitFor(() => expect(widgetCells()).toBe(0));
    expect(await screen.findByRole('button', { name: 'Undo' })).toBeTruthy();
    expect(screen.getByText('Widget removed')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Undo' }));

    await waitFor(() => expect(widgetCells()).toBe(1));
  });

  it('exits customize mode on Escape', async () => {
    render(<Harness />);
    expect(screen.getByText('Pick a card to put a widget in its place')).toBeTruthy();

    fireEvent.keyDown(window, { key: 'Escape' });

    await waitFor(() => expect(screen.queryByText('Pick a card to put a widget in its place')).toBeNull());
    expect(screen.queryByRole('button', { name: 'Done' })).toBeNull();
  });

  it('hides every widget from the toolbar', async () => {
    render(<Harness />);
    expect(widgetCells()).toBe(1);

    fireEvent.click(screen.getByRole('button', { name: 'Hide widgets' }));

    await waitFor(() => expect(widgetCells()).toBe(0));
  });
});
