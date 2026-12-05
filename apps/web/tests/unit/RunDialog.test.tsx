import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { RunDialog } from '../../src/features/runs/RunDialog';
import { actions } from './fixtures';
import { renderWithTheme } from './render';

/** W-C2 */
describe('RunDialog', () => {
  it('offers only enabled actions of the command kind and submits the selection', async () => {
    const onSubmit = vi.fn().mockResolvedValue(undefined);
    const user = userEvent.setup();
    renderWithTheme(
      <RunDialog open actions={actions} onClose={() => undefined} onSubmit={onSubmit} />,
    );

    // default command is deploy → Deploy actions only, disabled ones excluded
    expect(screen.getByRole('checkbox', { name: 'api' })).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: 'web' })).toBeInTheDocument();
    expect(screen.queryByRole('checkbox', { name: 'edge' })).not.toBeInTheDocument();
    expect(screen.queryByRole('checkbox', { name: 'api-smoke' })).not.toBeInTheDocument();

    const start = screen.getByRole('button', { name: /start/i });
    expect(start).toBeDisabled();
    await user.click(screen.getByRole('checkbox', { name: 'web' }));
    expect(start).toBeEnabled();
    await user.click(start);
    expect(onSubmit).toHaveBeenCalledWith('deploy', ['web']);
  });

  it('switching command resets the selection to that kind', async () => {
    const user = userEvent.setup();
    renderWithTheme(
      <RunDialog open actions={actions} onClose={() => undefined} onSubmit={vi.fn()} />,
    );
    await user.click(screen.getByRole('radio', { name: 'test' }));
    expect(screen.getByRole('checkbox', { name: 'api-smoke' })).toBeInTheDocument();
    expect(screen.queryByRole('checkbox', { name: 'web' })).not.toBeInTheDocument();
  });

  it('shows the server error message', async () => {
    const user = userEvent.setup();
    const onSubmit = vi
      .fn()
      .mockRejectedValue(new Error('A run is already active in this environment'));
    renderWithTheme(
      <RunDialog open actions={actions} onClose={() => undefined} onSubmit={onSubmit} />,
    );
    await user.click(screen.getByRole('checkbox', { name: 'api' }));
    await user.click(screen.getByRole('button', { name: /start/i }));
    expect(
      await screen.findByText('A run is already active in this environment'),
    ).toBeInTheDocument();
  });
});
