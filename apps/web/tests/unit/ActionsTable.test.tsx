import { screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ActionsTable } from '../../src/features/actions/ActionsTable';
import { actions, statusList } from './fixtures';
import { renderWithTheme } from './render';

/** W-C1 */
describe('ActionsTable', () => {
  it('renders every action with its state', () => {
    renderWithTheme(<ActionsTable actions={actions} statuses={statusList.statuses} />);
    const row = screen.getByRole('rowheader', { name: 'deploy.api' }).closest('tr');
    expect(row).not.toBeNull();
    expect(within(row as HTMLElement).getByText('processing')).toBeInTheDocument();
    expect(within(row as HTMLElement).getByText('kubernetes')).toBeInTheDocument();
    const edge = screen
      .getByRole('rowheader', { name: 'deploy.edge' })
      .closest('tr') as HTMLElement;
    expect(within(edge).getByText('disabled')).toBeInTheDocument();
    const web = screen.getByRole('rowheader', { name: 'deploy.web' }).closest('tr') as HTMLElement;
    expect(within(web).getByText('unknown')).toBeInTheDocument();
  });

  it('shows an empty state', () => {
    renderWithTheme(<ActionsTable actions={[]} statuses={[]} />);
    expect(screen.getByText(/no actions/i)).toBeInTheDocument();
  });
});
