import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { RunLog } from '../../src/features/runs/RunLog';

/** W-S1 · threat I4: log content is untrusted text */
describe('RunLog', () => {
  it('renders HTML/script in logs as inert text', () => {
    const hostile = '<img src=x onerror="window.__pwned=1"><script>window.__pwned=2</script>';
    const { container } = render(<RunLog text={hostile} truncated={false} />);
    expect(screen.getByText(hostile, { exact: false })).toBeInTheDocument();
    expect(container.querySelector('img')).toBeNull();
    expect(container.querySelector('script')).toBeNull();
    expect((window as unknown as { __pwned?: number }).__pwned).toBeUndefined();
  });

  it('marks truncated logs', () => {
    render(<RunLog text="tail" truncated />);
    expect(screen.getByText(/truncated/i)).toBeInTheDocument();
  });
});
