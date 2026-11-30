import React from 'react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Provider } from 'react-redux';
import { ReducersMapObject, combineReducers, configureStore } from '@reduxjs/toolkit';
import { TranslatorContext } from 'react-jhipster';

import entitiesReducers from 'app/entities/reducers';
import { getEntities as getAppCards } from 'app/entities/app-card/app-card.reducer';
import sharedReducers from 'app/shared/reducers';
import { getAccount } from 'app/shared/reducers/authentication';
import { getUsers } from 'app/shared/reducers/user-management';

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
  'landing.admin.fields.coverImage': 'Cover image',
  'landing.admin.fields.classification': 'Classification',
  'landing.admin.fields.classificationSelect': 'Select classification',
  'landing.admin.fields.classificationAddNew': 'Add new…',
  'landing.admin.fields.classificationCustom': 'New classification',
  'landing.admin.fields.developerNone': 'None',
  'landing.admin.fields.menuLinksPlaceholder': '[{"label":"Docs","url":"https://example.com/docs"}]',
  'landing.admin.fields.tagsPlaceholder': 'catalog, gateway, onboarding',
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
  'landing.admin.errors.coverUploadError': 'Could not read the cover image. Try another file.',
  'landing.admin.errors.coverTooLarge': 'Choose an image of 1 MB or smaller',
  'landing.admin.errors.coverWrongType': 'Choose a PNG, JPEG, GIF or WebP image',
  'landing.admin.submit': 'Create service',
  'landing.admin.cancel': 'Cancel',
};

const MENU_LINKS = '[{"label":"Docs","url":"https://example.com/docs"}]';

// R34: same production shape as the landing spec — entities reducers under `gateway`, no root `appCard`.
const createStore = (authorities: string[], cards: unknown[] = [], users: unknown[] = []) => {
  const store = configureStore({
    reducer: combineReducers({
      ...sharedReducers,
      gateway: combineReducers(entitiesReducers as ReducersMapObject),
    }),
  });
  store.dispatch({ type: getAccount.fulfilled.type, payload: { data: { activated: true, authorities } } });
  store.dispatch({ type: getAppCards.fulfilled.type, payload: { data: cards, headers: {} } });
  store.dispatch({ type: getUsers.fulfilled.type, payload: { data: users } });
  return store;
};

const renderForm = (
  authorities: string[] = ['ROLE_USER', 'ROLE_ADMIN'],
  { onClose = vi.fn(), onCreated = vi.fn(), cards = [], users = [] } = {},
) =>
  render(
    <Provider store={createStore(authorities, cards, users)}>
      <AdminAppForm onClose={onClose} onCreated={onCreated} />
    </Provider>,
  );

const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

const fillRequiredFields = (targetUrl: string, menuLinks = MENU_LINKS) => {
  type('Title', 'Release notes');
  type('Description', 'Every release your account can read');
  fireEvent.change(screen.getByLabelText('Classification'), { target: { value: '__add_new__' } });
  type('New classification', 'Productivity');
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

  it('offers distinct existing classifications from the loaded cards', () => {
    renderForm(['ROLE_ADMIN'], { cards: [{ classification: 'Platform' }, { classification: ' Data ' }, { classification: 'Data' }] });

    const options = Array.from(screen.getByLabelText('Classification').querySelectorAll('option'));
    expect(options.map(option => option.textContent)).toEqual(['Select classification', 'Data', 'Platform', 'Add new…']);
  });

  it('clears a chosen classification when switching to Add new', () => {
    renderForm(['ROLE_ADMIN'], { cards: [{ classification: 'Platform' }] });

    fireEvent.change(screen.getByLabelText('Classification'), { target: { value: 'Platform' } });
    fireEvent.change(screen.getByLabelText('Classification'), { target: { value: '__add_new__' } });

    expect((screen.getByLabelText('New classification') as HTMLInputElement).value).toBe('');
  });

  it('offers system users in the developer select and saves the login', async () => {
    const onCreated = vi.fn();
    renderForm(['ROLE_ADMIN'], {
      onCreated,
      users: [{ login: 'admin' }, { login: 'jdoe', firstName: 'Jane', lastName: 'Doe' }],
    });

    const options = Array.from(screen.getByLabelText('Developer').querySelectorAll('option'));
    expect(options.map(option => option.textContent)).toEqual(['None', 'admin', 'Jane Doe']);
    fireEvent.change(screen.getByLabelText('Developer'), { target: { value: 'jdoe' } });
    fillRequiredFields('https://example.com/tools');
    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(postMock).toHaveBeenCalledTimes(1));
    expect(postMock.mock.calls[0][1].developerName).toBe('jdoe');
    await waitFor(() => expect(onCreated).toHaveBeenCalled());
  });

  it('shows example placeholders for menu links and tags', () => {
    renderForm();

    expect(screen.getByLabelText('Menu links (JSON)').getAttribute('placeholder')).toContain('example.com');
    expect(screen.getByLabelText('Tags').getAttribute('placeholder')).toContain('catalog');
  });

  it('submits an existing classification after switching back from Add new', async () => {
    const onCreated = vi.fn();
    renderForm(['ROLE_ADMIN'], { onCreated, cards: [{ classification: 'Platform' }] });

    const classification = screen.getByLabelText('Classification');
    fireEvent.change(classification, { target: { value: '__add_new__' } });
    fireEvent.change(classification, { target: { value: 'Platform' } });
    expect(screen.queryByLabelText('New classification')).toBeNull();

    type('Title', 'Back to platform');
    type('Description', 'A description');
    type('Target URL', 'https://example.com/tools');
    type('Menu links (JSON)', MENU_LINKS);
    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(postMock).toHaveBeenCalledTimes(1));
    expect(postMock.mock.calls[0][1].classification).toBe('Platform');
    await waitFor(() => expect(onCreated).toHaveBeenCalled());
  });

  it('includes the chosen cover as a data URL in the POST body', async () => {
    renderForm();
    const file = new File([new Uint8Array(8)], 'cover.png', { type: 'image/png' });
    fireEvent.change(screen.getByLabelText('Cover image'), { target: { files: [file] } });
    fillRequiredFields('https://example.com');
    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(postMock).toHaveBeenCalled());
    const [, body] = postMock.mock.calls.at(-1)!;
    expect(body.coverImageUrl).toMatch(/^data:image\/png;base64,/);
  });

  it('omits coverImageUrl when no file is chosen', async () => {
    renderForm();
    fillRequiredFields('https://example.com');
    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));

    await waitFor(() => expect(postMock).toHaveBeenCalled());
    const [, body] = postMock.mock.calls.at(-1)!;
    expect(body).not.toHaveProperty('coverImageUrl');
  });

  it('rejects an SVG cover and blocks submission', async () => {
    renderForm();
    fireEvent.change(screen.getByLabelText('Cover image'), {
      target: { files: [new File([new Uint8Array(8)], 'cover.svg', { type: 'image/svg+xml' })] },
    });
    expect(screen.getByText('Choose a PNG, JPEG, GIF or WebP image')).toBeTruthy();
    fillRequiredFields('https://example.com');
    fireEvent.click(screen.getByRole('button', { name: 'Create service' }));
    // Flush the async submit path: a synchronous assertion here would pass even if the POST follows.
    await act(async () => {
      await Promise.resolve();
    });
    expect(postMock).not.toHaveBeenCalled();
  });
});
