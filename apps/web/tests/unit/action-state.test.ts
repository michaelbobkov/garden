import { describe, expect, it } from 'vitest';
import { ACTION_STATES, stateLabel, stateTheme } from '../../src/domain/action-state';

/** W-U2 */
describe('action state presentation', () => {
  it('maps every contract state to a Gravity label theme', () => {
    expect(ACTION_STATES).toEqual(['ready', 'not-ready', 'processing', 'failed', 'unknown']);
    expect(stateTheme('ready')).toBe('success');
    expect(stateTheme('failed')).toBe('danger');
    expect(stateTheme('processing')).toBe('info');
    expect(stateTheme('not-ready')).toBe('warning');
    expect(stateTheme('unknown')).toBe('unknown');
  });

  it('falls back to unknown for missing state', () => {
    expect(stateTheme(undefined)).toBe('unknown');
    expect(stateLabel(undefined)).toBe('unknown');
    expect(stateLabel('not-ready')).toBe('not ready');
  });
});
