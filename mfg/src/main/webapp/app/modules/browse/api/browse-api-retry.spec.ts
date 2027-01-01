import axios from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { fetchNearby, parseRetryAfterSeconds, retryDelayMsFor } from './browse-api';

const payload = { offers: [], returned: 0, total: 0, hasMore: false };
const params = { lat: 24.7136, lon: 46.6753 };

const throttled = (headers?: Record<string, string>) => ({
  response: { status: 429, headers: headers ?? {} },
});

describe('nearby 429 retry-backoff', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  it('parses Retry-After seconds', () => {
    expect(parseRetryAfterSeconds('2')).toBe(2);
    expect(parseRetryAfterSeconds('0')).toBe(0);
    expect(parseRetryAfterSeconds(undefined)).toBe(1);
    expect(parseRetryAfterSeconds('not-a-number')).toBe(1);
  });

  it('caps Retry-After at five seconds', () => {
    expect(retryDelayMsFor('5')).toBe(5000);
    expect(retryDelayMsFor('6')).toBeNull();
    expect(retryDelayMsFor(undefined)).toBe(1000);
  });

  it('waits Retry-After seconds and retries once on 429', async () => {
    vi.useFakeTimers();
    const getSpy = vi
      .spyOn(axios, 'get')
      .mockRejectedValueOnce(throttled({ 'retry-after': '2' }))
      .mockResolvedValueOnce({ data: payload });

    const pending = fetchNearby(params);
    await vi.advanceTimersByTimeAsync(1999);
    expect(getSpy).toHaveBeenCalledTimes(1);

    await vi.advanceTimersByTimeAsync(1);
    await expect(pending).resolves.toEqual(payload);
    expect(getSpy).toHaveBeenCalledTimes(2);
  });

  it('defaults to one second when Retry-After is absent', async () => {
    vi.useFakeTimers();
    const getSpy = vi.spyOn(axios, 'get').mockRejectedValueOnce(throttled()).mockResolvedValueOnce({ data: payload });

    const pending = fetchNearby(params);
    await vi.advanceTimersByTimeAsync(999);
    expect(getSpy).toHaveBeenCalledTimes(1);

    await vi.advanceTimersByTimeAsync(1);
    await expect(pending).resolves.toEqual(payload);
  });

  it('does not retry when Retry-After exceeds five seconds', async () => {
    const error = throttled({ 'retry-after': '10' });
    const getSpy = vi.spyOn(axios, 'get').mockRejectedValue(error);

    await expect(fetchNearby(params)).rejects.toBe(error);
    expect(getSpy).toHaveBeenCalledTimes(1);
  });

  it('throws when the single retry also fails', async () => {
    vi.useFakeTimers();
    const error = throttled({ 'retry-after': '1' });
    const getSpy = vi.spyOn(axios, 'get').mockRejectedValue(error);

    const pending = fetchNearby(params);
    const assertion = expect(pending).rejects.toBe(error);
    await vi.advanceTimersByTimeAsync(1000);
    await assertion;
    expect(getSpy).toHaveBeenCalledTimes(2);
  });

  it('does not retry non-429 errors', async () => {
    const error = { response: { status: 500, headers: {} } };
    const getSpy = vi.spyOn(axios, 'get').mockRejectedValue(error);

    await expect(fetchNearby(params)).rejects.toBe(error);
    expect(getSpy).toHaveBeenCalledTimes(1);
  });
});
