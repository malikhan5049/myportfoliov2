import React from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Provider } from 'react-redux';
import { ReducersMapObject, combineReducers, configureStore } from '@reduxjs/toolkit';
import { TranslatorContext } from 'react-jhipster';

import entitiesReducers from 'app/entities/reducers';
import sharedReducers from 'app/shared/reducers';
import { getAccount } from 'app/shared/reducers/authentication';

const { getMock, postMock } = vi.hoisted(() => ({ getMock: vi.fn(), postMock: vi.fn() }));

vi.mock('axios', () => ({
  default: { get: getMock, post: postMock },
  // serializeAxiosError (reducer.utils) calls the named axios export on every rejected action.
  isAxiosError: (value: unknown) => Boolean((value as { isAxiosError?: boolean } | null)?.isAxiosError),
}));

import { AdminAppForm } from './admin-app-form';

const translations = {
  'landing.admin.title': 'Add a service',
  'landing.admin.subtitle': 'Publish a card to the catalog',
  'landing.admin.fields.title': 'Title',
  'landing.admin.fields.description': 'Description',
  'landing.admin.fields.classification': 'Classification',
  'landing.admin.fields.targetUrl': 'Target URL',
  'landing.admin.fields.menuLinks': 'Menu links (JSON)',
  'landing.admin.fields.tags': 'Tags',
  'landing.admin.fields.developerName': 'Developer',
  'landing.admin.fields.setupMinutes': 'Setup minutes',
  'landing.admin.fields.addedDate': 'Added on',
  'landing.admin.fields.upvotes': 'Upvotes',
  'landing.admin.fields.downvotes': 'Downvotes',
  'landing.admin.fields.commentCount': 'Comments',
  'landing.admin.fields.impressions': 'Views',
  'landing.admin.errors.targetUrl': 'Enter an absolute URL, for example https://example.com',
  'landing.admin.errors.menuLinks': 'Menu links must be a JSON array or object',
  'landing.admin.errors.number': 'Enter a whole number',
  'landing.admin.errors.negative': 'Enter zero or more',
  'landing.admin.errors.createFailed': 'Could not create the service. Review the fields and try again.',
  'landing.admin.submit': 'Create service',
  'landing.admin.cancel': 'Cancel',
};

const MENU_LINKS = '[{"labelKey":"blogLanding.menu.posts","targetUrl":"/blog/posts"}]';

// R34: same production shape as the landing spec — entities reducers under `gateway`, no root `appCard`.
const createStore = (authorities: string[]) => {
  const store = configureStore({
    reducer: combineReducers({
      ...sharedReducers,
      gateway: combineReducers(entitiesReducers as ReducersMapObject),
    }),
  });
  store.dispatch({ type: getAccount.fulfilled.type, payload: { data: { activated: true, authorities } } });
  return store;
};

const renderForm = (authorities: string[] = ['ROLE_USER', 'ROLE_ADMIN'], { onClose = vi.fn(), onCreated = vi.fn() } = {}) =>
  render(
    <Provider store={createStore(authorities)}>
      <AdminAppForm onClose={onClose} onCreated={onCreated} />
    </Provider>,
  );

const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

const fillRequiredFields = (targetUrl: string, menuLinks = MENU_LINKS) => {
  type('Title', 'Release notes');
  type('Description', 'Every release your account can read');
  type('Classification', 'Productivity');
  type('Target URL', targetUrl);
  type('Menu links (JSON)', menuLinks);
};

describe('AdminAppForm', () => {
  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', translations);

    getMock.mockReset();
    getMock.mockResolvedValue({ data: [], headers: {} });
    postMock.mockReset();
    postMock.mockResolvedValue({ data: { id: 99 } });
  });

  it('renders nothing for an account without the admin authority', () => {
    const { container } = renderForm(['ROLE_USER']);

    expect(container.innerHTML).toBe('');
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(screen.queryByLabelText('Title')).toBeNull();
  });

  it('creates an external card with the entered menu links and counters', async () => {
    const onCreated = vi.fn();
    renderForm(['ROLE_USER', 'ROLE_ADMIN'], { onCreated });

    fillRequiredFields('https://example.com/tools');
    type('Upvotes', '5');
    type('Downvotes', '1');
    type('Comments', '2');
    type('Views', '10');

    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(postMock).toHaveBeenCalledTimes(1));

    const [url, body] = postMock.mock.calls[0];
    expect(url).toBe('api/app-cards');
    expect(body.internal).toBe(false);
    expect(body.targetUrl).toBe('https://example.com/tools');
    expect(body.menuLinks).toBe(MENU_LINKS);
    expect(body.title).toBe('Release notes');
    expect(body.classification).toBe('Productivity');
    expect(body.upvotes).toBe(5);
    expect(body.downvotes).toBe(1);
    expect(body.commentCount).toBe(2);
    expect(body.impressions).toBe(10);
    await waitFor(() => expect(onCreated).toHaveBeenCalled());
  });

  it('rejects a relative target url instead of creating the card', async () => {
    renderForm();

    fillRequiredFields('/blog/posts');

    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(screen.getByText('Enter an absolute URL, for example https://example.com')).toBeTruthy());
    expect(postMock).not.toHaveBeenCalled();
  });

  it('rejects menu links that are not JSON', async () => {
    renderForm();

    fillRequiredFields('https://example.com/tools', 'posts, comments');

    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(screen.getByText('Menu links must be a JSON array or object')).toBeTruthy());
    expect(postMock).not.toHaveBeenCalled();
  });

  it('surfaces the failure and does not report success when the API rejects the create', async () => {
    const onCreated = vi.fn();
    postMock.mockRejectedValue(
      Object.assign(new Error('Request failed with status code 400'), {
        isAxiosError: true,
        response: { status: 400, data: { message: 'error.http.400' } },
      }),
    );
    renderForm(['ROLE_USER', 'ROLE_ADMIN'], { onCreated });

    fillRequiredFields('https://example.com/tools');

    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    const alert = await screen.findByRole('alert');
    expect(alert.getAttribute('data-cy')).toBe('adminAppError');
    expect(alert.textContent).toContain('Could not create the service');
    expect(onCreated).not.toHaveBeenCalled();
    // The dialog stays open so the admin can fix the input and retry.
    expect(screen.getByRole('dialog')).toBeTruthy();
  });

  it('rejects fractional counters instead of silently clamping them', async () => {
    renderForm();

    fillRequiredFields('https://example.com/tools');
    type('Upvotes', '2.5');

    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(screen.getByText('Enter a whole number')).toBeTruthy());
    expect(postMock).not.toHaveBeenCalled();
  });

  it('rejects negative counters with their own message', async () => {
    renderForm();

    fillRequiredFields('https://example.com/tools');
    type('Downvotes', '-3');

    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(screen.getByText('Enter zero or more')).toBeTruthy());
    expect(postMock).not.toHaveBeenCalled();
  });

  it('reports a negative decimal counter as below zero rather than as a malformed integer', async () => {
    renderForm();

    fillRequiredFields('https://example.com/tools');
    type('Upvotes', '-1.5');

    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(screen.getByText('Enter zero or more')).toBeTruthy());
    expect(screen.queryByText('Enter a whole number')).toBeNull();
    expect(postMock).not.toHaveBeenCalled();
  });

  it('closes the dialog without creating anything when cancelled', () => {
    const onClose = vi.fn();
    const onCreated = vi.fn();
    renderForm(['ROLE_USER', 'ROLE_ADMIN'], { onClose, onCreated });

    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));

    expect(onClose).toHaveBeenCalled();
    expect(onCreated).not.toHaveBeenCalled();
    expect(postMock).not.toHaveBeenCalled();
  });
});
