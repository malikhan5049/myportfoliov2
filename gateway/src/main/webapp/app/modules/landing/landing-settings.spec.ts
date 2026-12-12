import { DEFAULT_LANDING_SETTINGS } from './landing-settings';

describe('landing settings defaults', () => {
  it('opens the catalog in compact density', () => {
    expect(DEFAULT_LANDING_SETTINGS.density).toBe('compact');
  });
});
