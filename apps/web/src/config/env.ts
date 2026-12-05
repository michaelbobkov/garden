import { z } from 'zod';

/**
 * The only place that reads build-time environment (import.meta.env). Values are validated and
 * the app fails fast on invalid configuration. The API base path must be same-origin.
 */
const envSchema = z.object({
  VITE_API_BASE_PATH: z
    .string()
    .regex(/^\/[A-Za-z0-9_-]+(\/[A-Za-z0-9_-]+)*$/, 'must be a same-origin path like /api')
    .default('/api'),
  VITE_STATUS_POLL_MS: z.coerce.number().int().min(2_000).max(60_000).default(10_000),
  VITE_RUN_POLL_MS: z.coerce.number().int().min(500).max(10_000).default(2_000),
});

export interface AppEnv {
  apiBasePath: string;
  statusPollMs: number;
  runPollMs: number;
}

export function parseEnv(raw: Record<string, unknown>): AppEnv {
  const parsed = envSchema.parse(raw);
  return {
    apiBasePath: parsed.VITE_API_BASE_PATH,
    statusPollMs: parsed.VITE_STATUS_POLL_MS,
    runPollMs: parsed.VITE_RUN_POLL_MS,
  };
}

export function loadEnv(): AppEnv {
  return parseEnv(import.meta.env);
}
