import type { ActionState } from '../api/schemas';

export const ACTION_STATES: readonly ActionState[] = [
  'ready',
  'not-ready',
  'processing',
  'failed',
  'unknown',
];

export type StateTheme = 'success' | 'warning' | 'info' | 'danger' | 'unknown';

const THEMES: Record<ActionState, StateTheme> = {
  ready: 'success',
  'not-ready': 'warning',
  processing: 'info',
  failed: 'danger',
  unknown: 'unknown',
};

export function stateTheme(state: ActionState | undefined): StateTheme {
  return state ? THEMES[state] : 'unknown';
}

export function stateLabel(state: ActionState | undefined): string {
  return (state ?? 'unknown').replace('-', ' ');
}
