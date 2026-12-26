import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import React from 'react';

import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { TranslatorContext } from 'react-jhipster';

import globalI18n from '../../i18n/en/global.json';

const { registerPwaMock, applyServiceWorkerUpdateMock } = vi.hoisted(() => ({
  registerPwaMock: vi.fn(),
  applyServiceWorkerUpdateMock: vi.fn(),
}));

vi.mock('./register-sw', () => ({
  registerPwa: registerPwaMock,
  applyServiceWorkerUpdate: applyServiceWorkerUpdateMock,
}));

import PwaUpdatePrompt from './PwaUpdatePrompt';

const pwaCopy = (
  globalI18n as {
    global: { pwa: { updateAvailable: string; updateNow: string; later: string; offlineReady: string } };
  }
).global.pwa;

describe('PwaUpdatePrompt', () => {
  let callbacks: { onNeedRefresh?: () => void; onOfflineReady?: () => void };
  let unsubscribe: ReturnType<typeof vi.fn>;

  beforeEach(() => {
    TranslatorContext.setDefaultLocale('en');
    TranslatorContext.setLocale('en');
    TranslatorContext.registerTranslations('en', globalI18n);
    callbacks = {};
    unsubscribe = vi.fn();
    applyServiceWorkerUpdateMock.mockReset();
    applyServiceWorkerUpdateMock.mockResolvedValue(undefined);
    registerPwaMock.mockReset();
    registerPwaMock.mockImplementation((options: typeof callbacks) => {
      callbacks = options;
      return unsubscribe;
    });
  });

  afterEach(() => {
    cleanup();
  });

  it('registers for updates on mount and unsubscribes on unmount', () => {
    const { unmount } = render(<PwaUpdatePrompt />);

    expect(registerPwaMock).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('status')).toBeNull();

    unmount();
    expect(unsubscribe).toHaveBeenCalledTimes(1);
  });

  it('shows the translated update prompt when a refresh is needed', () => {
    render(<PwaUpdatePrompt />);

    act(() => {
      callbacks.onNeedRefresh?.();
    });

    expect(screen.getByRole('status').textContent).toContain(pwaCopy.updateAvailable);
    expect(screen.getByText(pwaCopy.updateNow)).not.toBeNull();
    expect(screen.getByText(pwaCopy.later)).not.toBeNull();
  });

  it('applies the service worker update when Update is clicked', () => {
    const { container } = render(<PwaUpdatePrompt />);

    act(() => {
      callbacks.onNeedRefresh?.();
    });

    const update = container.querySelector<HTMLButtonElement>('[data-cy="pwa-update"]');
    expect(update).not.toBeNull();
    fireEvent.click(update!);

    expect(applyServiceWorkerUpdateMock).toHaveBeenCalledTimes(1);
  });

  it('dismisses the update prompt when Later is clicked', () => {
    const { container } = render(<PwaUpdatePrompt />);

    act(() => {
      callbacks.onNeedRefresh?.();
    });

    const later = container.querySelector<HTMLButtonElement>('[data-cy="pwa-dismiss"]');
    expect(later).not.toBeNull();
    fireEvent.click(later!);

    expect(screen.queryByRole('status')).toBeNull();
    expect(applyServiceWorkerUpdateMock).not.toHaveBeenCalled();
  });

  it('shows and dismisses the offline-ready message', () => {
    const { container } = render(<PwaUpdatePrompt />);

    act(() => {
      callbacks.onOfflineReady?.();
    });

    expect(screen.getByRole('status').textContent).toContain(pwaCopy.offlineReady);
    const dismiss = container.querySelector<HTMLButtonElement>('[data-cy="pwa-dismiss"]');
    expect(dismiss).not.toBeNull();
    fireEvent.click(dismiss!);

    expect(screen.queryByRole('status')).toBeNull();
  });

  it('prefers the update prompt over the offline-ready message', () => {
    render(<PwaUpdatePrompt />);

    act(() => {
      callbacks.onOfflineReady?.();
    });
    act(() => {
      callbacks.onNeedRefresh?.();
    });

    expect(screen.getByRole('status').textContent).toContain(pwaCopy.updateAvailable);
    expect(screen.getByText(pwaCopy.updateNow)).not.toBeNull();
  });
});
