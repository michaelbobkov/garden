import { z } from 'zod';

/** Runtime schemas mirroring contracts/openapi.yaml (v1). Responses are validated (API10). */

export const roleSchema = z.enum(['VIEWER', 'OPERATOR']);
export const actionKindSchema = z.enum(['Build', 'Deploy', 'Run', 'Test']);
export const actionStateSchema = z.enum(['ready', 'not-ready', 'processing', 'failed', 'unknown']);
export const runCommandSchema = z.enum(['build', 'deploy', 'test']);
export const runStateSchema = z.enum(['queued', 'running', 'succeeded', 'failed', 'timed_out']);

export const meSchema = z.object({ principal: z.string(), roles: z.array(roleSchema) });
export const projectSchema = z.object({ name: z.string(), environments: z.array(z.string()) });

export const actionSchema = z.object({
  key: z.string(),
  kind: actionKindSchema,
  name: z.string(),
  type: z.string(),
  disabled: z.boolean(),
  dependencies: z.array(z.string()),
  dependents: z.array(z.string()),
});
export const actionListSchema = z.object({
  environment: z.string(),
  actions: z.array(actionSchema),
});

export const actionStatusSchema = z.object({ key: z.string(), state: actionStateSchema });
export const statusListSchema = z.object({
  environment: z.string(),
  fetchedAt: z.string(),
  statuses: z.array(actionStatusSchema),
});

export const runSummarySchema = z.object({
  id: z.string(),
  environment: z.string(),
  command: runCommandSchema,
  actions: z.array(z.string()),
  state: runStateSchema,
  requestedBy: z.string(),
  createdAt: z.string(),
  startedAt: z.string().nullable().optional(),
  finishedAt: z.string().nullable().optional(),
  exitCode: z.number().int().nullable().optional(),
});
export const runSchema = runSummarySchema.extend({ log: z.string(), logTruncated: z.boolean() });
export const runListSchema = z.object({ runs: z.array(runSummarySchema) });

export const problemSchema = z.looseObject({
  title: z.string().optional(),
  status: z.number().optional(),
  traceId: z.string().optional(),
});

export type Role = z.infer<typeof roleSchema>;
export type ActionKind = z.infer<typeof actionKindSchema>;
export type ActionState = z.infer<typeof actionStateSchema>;
export type RunCommand = z.infer<typeof runCommandSchema>;
export type RunState = z.infer<typeof runStateSchema>;
export type Me = z.infer<typeof meSchema>;
export type Project = z.infer<typeof projectSchema>;
export type Action = z.infer<typeof actionSchema>;
export type ActionList = z.infer<typeof actionListSchema>;
export type ActionStatus = z.infer<typeof actionStatusSchema>;
export type StatusList = z.infer<typeof statusListSchema>;
export type RunSummary = z.infer<typeof runSummarySchema>;
export type Run = z.infer<typeof runSchema>;
export type RunList = z.infer<typeof runListSchema>;
