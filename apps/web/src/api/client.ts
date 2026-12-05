import type { z } from 'zod';
import {
  actionListSchema,
  meSchema,
  problemSchema,
  projectSchema,
  runListSchema,
  runSchema,
  statusListSchema,
  type ActionList,
  type Me,
  type Project,
  type Run,
  type RunCommand,
  type RunList,
  type StatusList,
} from './schemas';

/** Error with a user-presentable message (problem title) and HTTP status (0 = network). */
export class ApiError extends Error {
  readonly status: number;
  readonly traceId: string | undefined;

  constructor(status: number, message: string, traceId?: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.traceId = traceId;
  }
}

export interface ApiClient {
  me(): Promise<Me>;
  project(): Promise<Project>;
  actions(environment: string): Promise<ActionList>;
  statuses(environment: string): Promise<StatusList>;
  startRun(environment: string, command: RunCommand, actions: string[]): Promise<Run>;
  run(id: string): Promise<Run>;
  runs(limit?: number): Promise<RunList>;
}

type FetchFn = (input: string, init: RequestInit) => Promise<Response>;

const CSRF_COOKIE = 'XSRF-TOKEN';
const CSRF_HEADER = 'X-XSRF-TOKEN';

function readCookie(name: string): string | undefined {
  for (const part of document.cookie.split(';')) {
    const [k, ...v] = part.trim().split('=');
    if (k === name) {
      return decodeURIComponent(v.join('='));
    }
  }
  return undefined;
}

export function createApiClient(
  basePath: string,
  fetchFn: FetchFn = (i, r) => fetch(i, r),
): ApiClient {
  async function request<T>(
    path: string,
    schema: z.ZodType<T>,
    init: { method: 'GET' | 'POST'; body?: unknown } = { method: 'GET' },
  ): Promise<T> {
    const headers = new Headers({ Accept: 'application/json' });
    let body: string | undefined;
    if (init.method !== 'GET') {
      headers.set('Content-Type', 'application/json');
      const token = readCookie(CSRF_COOKIE);
      if (token) {
        headers.set(CSRF_HEADER, token);
      }
      body = JSON.stringify(init.body);
    }
    let response: Response;
    try {
      response = await fetchFn(`${basePath}${path}`, {
        method: init.method,
        headers,
        credentials: 'same-origin',
        cache: 'no-store',
        ...(body === undefined ? {} : { body }),
      });
    } catch {
      throw new ApiError(0, 'Network error: the API is unreachable');
    }
    const payload: unknown = await response.json().catch(() => undefined);
    if (!response.ok) {
      const problem = problemSchema.safeParse(payload);
      const title =
        problem.success && problem.data.title
          ? problem.data.title
          : `Request failed (${response.status})`;
      throw new ApiError(
        response.status,
        title,
        problem.success ? problem.data.traceId : undefined,
      );
    }
    const parsed = schema.safeParse(payload);
    if (!parsed.success) {
      throw new ApiError(response.status, 'Unexpected response from the API');
    }
    return parsed.data;
  }

  const env = (e: string) => `/v1/environments/${encodeURIComponent(e)}`;

  return {
    me: () => request('/v1/me', meSchema),
    project: () => request('/v1/project', projectSchema),
    actions: (e) => request(`${env(e)}/actions`, actionListSchema),
    statuses: (e) => request(`${env(e)}/status`, statusListSchema),
    startRun: (e, command, actions) =>
      request(`${env(e)}/runs`, runSchema, { method: 'POST', body: { command, actions } }),
    run: (id) => request(`/v1/runs/${encodeURIComponent(id)}`, runSchema),
    runs: (limit = 20) => request(`/v1/runs?limit=${String(limit)}`, runListSchema),
  };
}
