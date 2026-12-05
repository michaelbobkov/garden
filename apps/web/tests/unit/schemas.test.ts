import { describe, expect, it } from 'vitest';
import { actionListSchema, runSchema, statusListSchema } from '../../src/api/schemas';
import { actionList, run, statusList } from './fixtures';

/** W-U5 · zod schemas mirror contracts/openapi.yaml */
describe('schemas', () => {
  it('accept contract-shaped payloads', () => {
    expect(actionListSchema.parse(actionList)).toEqual(actionList);
    expect(statusListSchema.parse(statusList)).toEqual(statusList);
    expect(runSchema.parse(run)).toEqual(run);
  });

  it('reject unknown enum values', () => {
    expect(() =>
      statusListSchema.parse({ ...statusList, statuses: [{ key: 'a', state: 'exploded' }] }),
    ).toThrow();
    expect(() => runSchema.parse({ ...run, command: 'exec' })).toThrow();
  });

  it('accept null optional run timestamps', () => {
    expect(
      runSchema.parse({ ...run, startedAt: null, finishedAt: null, exitCode: null }).startedAt,
    ).toBeNull();
  });
});
