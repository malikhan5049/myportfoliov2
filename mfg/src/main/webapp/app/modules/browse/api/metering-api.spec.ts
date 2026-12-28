import axios from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { API_BASE, ensureAnonymousIdentity, recordUsage, type UsageResponse } from './metering-api';

const usageResponse: UsageResponse = {
  allowed: true,
  feature: 'map_session',
  costUnits: 1,
  used: 1,
  limit: 120,
  earnedCredits: 0,
  remaining: 119,
  periodStart: '2026-12-01T00:00:00Z',
  periodEnd: '2027-01-01T00:00:00Z',
};

afterEach(() => {
  vi.restoreAllMocks();
});

describe('metering-api', () => {
  it('exports the mfg service API base', () => {
    expect(API_BASE).toBe('/services/mfg/api');
  });

  it('ensureAnonymousIdentity posts an empty body and returns the issued user key', async () => {
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: { userKey: 'anon:abc' } } as never);

    await expect(ensureAnonymousIdentity()).resolves.toBe('anon:abc');
    expect(postSpy).toHaveBeenCalledTimes(1);
    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/identity/anonymous', {});
  });

  it('recordUsage posts the feature and returns the typed usage response', async () => {
    const postSpy = vi.spyOn(axios, 'post').mockResolvedValue({ data: usageResponse } as never);

    const result = await recordUsage('map_session');

    expect(postSpy).toHaveBeenCalledTimes(1);
    expect(postSpy).toHaveBeenCalledWith('/services/mfg/api/me/usage', { feature: 'map_session' });
    expect(result).toEqual(usageResponse);
    expect(result.allowed).toBe(true);
    expect(result.remaining).toBe(119);
  });

  it('returns denied usage responses without throwing', async () => {
    const denied: UsageResponse = { ...usageResponse, allowed: false, used: 120, remaining: 0 };
    vi.spyOn(axios, 'post').mockResolvedValue({ data: denied } as never);

    await expect(recordUsage('map_session')).resolves.toEqual(denied);
  });

  it('propagates request failures', async () => {
    vi.spyOn(axios, 'post').mockRejectedValue(new Error('network down'));

    await expect(recordUsage('map_session')).rejects.toThrow('network down');
    await expect(ensureAnonymousIdentity()).rejects.toThrow('network down');
  });
});
