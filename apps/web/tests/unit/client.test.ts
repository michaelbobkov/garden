import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, createApiClient } from '../../src/api/client';
import { actionList, run } from './fixtures';

function jsonResponse(body: unknown, status = 200, type = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': type } });
}

/** W-U4 · threats E2 (CSRF), API10 (validate responses) */
describe('api client', () => {
  afterEach(() => {
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/';
  });

  it('GETs same-origin JSON and validates it', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(actionList));
    const api = createApiClient('/api', fetchMock);
    await expect(api.actions('local')).resolves.toEqual(actionList);
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('/api/v1/environments/local/actions');
    expect(init.credentials).toBe('same-origin');
    expect(init.method).toBe('GET');
  });

  it('encodes path segments', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(jsonResponse({ ...actionList, environment: 'a/b' }));
    await createApiClient('/api', fetchMock).actions('a/b');
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/v1/environments/a%2Fb/actions');
  });

  it('rejects responses that do not match the contract', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(jsonResponse({ environment: 'local', actions: [{ key: 1 }] }));
    await expect(createApiClient('/api', fetchMock).actions('local')).rejects.toBeInstanceOf(
      ApiError,
    );
  });

  it('turns problem+json into ApiError with status and title only', async () => {
    const fetchMock = vi
      .fn()
      .mockResolvedValue(
        jsonResponse(
          { title: 'Garden command failed', status: 502, traceId: 'abc' },
          502,
          'application/problem+json',
        ),
      );
    const error = await createApiClient('/api', fetchMock)
      .project()
      .catch((e: unknown) => e);
    expect(error).toBeInstanceOf(ApiError);
    expect((error as ApiError).status).toBe(502);
    expect((error as ApiError).message).toBe('Garden command failed');
    expect((error as ApiError).traceId).toBe('abc');
  });

  it('POSTs runs with the CSRF header from the XSRF-TOKEN cookie', async () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(run, 202));
    const result = await createApiClient('/api', fetchMock).startRun('local', 'deploy', ['api']);
    expect(result.id).toBe(run.id);
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('/api/v1/environments/local/runs');
    expect(init.method).toBe('POST');
    expect(init.credentials).toBe('same-origin');
    const headers = new Headers(init.headers);
    expect(headers.get('X-XSRF-TOKEN')).toBe('token-123');
    expect(headers.get('Content-Type')).toBe('application/json');
    expect(JSON.parse(init.body as string)).toEqual({ command: 'deploy', actions: ['api'] });
  });

  it('maps network failures to ApiError', async () => {
    const fetchMock = vi.fn().mockRejectedValue(new TypeError('Failed to fetch'));
    await expect(createApiClient('/api', fetchMock).me()).rejects.toMatchObject({ status: 0 });
  });
});
