import { describe, expect, it } from 'vitest';
import { parseEnv } from '../../src/config/env';

/** W-U3 */
describe('parseEnv', () => {
  it('applies safe defaults', () => {
    expect(parseEnv({})).toEqual({ apiBasePath: '/api', statusPollMs: 10_000, runPollMs: 2_000 });
  });

  it('accepts valid overrides', () => {
    expect(
      parseEnv({
        VITE_API_BASE_PATH: '/garden/api',
        VITE_STATUS_POLL_MS: '5000',
        VITE_RUN_POLL_MS: '1000',
      }),
    ).toEqual({ apiBasePath: '/garden/api', statusPollMs: 5000, runPollMs: 1000 });
  });

  it.each(['https://evil.example/api', '//evil.example', 'api', '/api/../x', '/api?x=1'])(
    'rejects non same-origin base path %s',
    (value) => {
      expect(() => parseEnv({ VITE_API_BASE_PATH: value })).toThrow();
    },
  );

  it.each([
    ['VITE_STATUS_POLL_MS', '100'],
    ['VITE_RUN_POLL_MS', '999999'],
    ['VITE_RUN_POLL_MS', 'abc'],
  ])('rejects out of range %s=%s', (key, value) => {
    expect(() => parseEnv({ [key]: value })).toThrow();
  });
});
