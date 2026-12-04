import { describe, expect, it, vi } from 'vitest';
import { act, renderHook, waitFor } from '@testing-library/react';

import type { IAppCard } from 'app/shared/model/app-card.model';

const getMock = vi.hoisted(() => vi.fn());

vi.mock('axios', () => ({ default: { get: getMock } }));

import { serviceStatusFor, useServiceStatus } from './use-service-status';

describe('useServiceStatus', () => {
  it('fetches api/gateway/service-status exactly once and lowercases ids', async () => {
    getMock.mockResolvedValue({
      data: [
        { serviceId: 'BLOG', status: 'UP' },
        { serviceId: 'Store', status: 'DOWN' },
      ],
    });

    const { result, rerender } = renderHook(() => useServiceStatus());

    await waitFor(() => expect(result.current).toEqual({ blog: 'UP', store: 'DOWN' }));
    rerender();
    expect(getMock).toHaveBeenCalledTimes(1);
    expect(getMock).toHaveBeenCalledWith('api/gateway/service-status');
  });

  it('returns null while loading and null after a rejected request', async () => {
    getMock.mockClear();
    let rejectRequest!: (error: Error) => void;
    const pending = new Promise((_resolve, reject) => {
      rejectRequest = reject;
    });
    // Mark handled up-front; Vitest's unhandled-rejection reporter otherwise attributes
    // the mock's rejection to the mock line before the hook's catch runs.
    pending.catch(() => undefined);
    getMock.mockReturnValue(pending);

    const { result } = renderHook(() => useServiceStatus());

    expect(result.current).toBeNull();
    await act(async () => {
      rejectRequest(new Error('offline'));
      // Await the rejection tick so the hook's .catch runs inside act before we assert.
      await pending.catch(() => undefined);
    });
    expect(getMock).toHaveBeenCalledTimes(1);
    expect(result.current).toBeNull();
  });
});

describe('serviceStatusFor', () => {
  const card = (serviceKey?: string) => ({ serviceKey }) as IAppCard;

  it('returns undefined for a card without serviceKey', () => {
    expect(serviceStatusFor(card(undefined), { blog: 'UP' })).toBeUndefined();
  });

  it('returns undefined when the status map is null', () => {
    expect(serviceStatusFor(card('blog'), null)).toBeUndefined();
  });

  it('returns undefined when the status map is undefined', () => {
    expect(serviceStatusFor(card('blog'), undefined)).toBeUndefined();
  });

  it('returns NOT_RUNNING when the key is absent from the map', () => {
    expect(serviceStatusFor(card('store'), { blog: 'UP' })).toBe('NOT_RUNNING');
  });

  it('looks up the key case-insensitively', () => {
    expect(serviceStatusFor(card('Blog'), { blog: 'DOWN' })).toBe('DOWN');
  });
});
