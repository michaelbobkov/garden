import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ApiError, type ApiClient } from '../../src/api/client';
import { App } from '../../src/app/App';
import { actionList, operator, project, run, statusList, viewer } from './fixtures';
import { renderWithTheme } from './render';

vi.mock('../../src/features/graph/ActionGraph', () => ({
  ActionGraph: ({ actions }: { actions: unknown[] }) => (
    <div data-testid="graph">graph:{actions.length}</div>
  ),
}));

function fakeApi(overrides: Partial<ApiClient> = {}): ApiClient {
  return {
    me: vi.fn().mockResolvedValue(viewer),
    project: vi.fn().mockResolvedValue(project),
    actions: vi.fn().mockResolvedValue(actionList),
    statuses: vi.fn().mockResolvedValue(statusList),
    startRun: vi.fn().mockResolvedValue(run),
    run: vi.fn().mockResolvedValue(run),
    runs: vi.fn().mockResolvedValue({ runs: [] }),
    ...overrides,
  };
}

/** W-C3 */
describe('App', () => {
  it('loads the project, first environment, graph and table', async () => {
    const api = fakeApi();
    renderWithTheme(<App api={api} statusPollMs={60_000} runPollMs={60_000} />);
    expect(await screen.findByText('garden-ui')).toBeInTheDocument();
    expect(await screen.findByTestId('graph')).toHaveTextContent('graph:5');
    expect(api.actions).toHaveBeenCalledWith('local');
    await userEvent.click(screen.getByRole('tab', { name: /actions/i }));
    expect(await screen.findByText('deploy.web')).toBeInTheDocument();
  });

  it('hides run controls for viewers', async () => {
    renderWithTheme(<App api={fakeApi()} statusPollMs={60_000} runPollMs={60_000} />);
    await screen.findByText('garden-ui');
    expect(screen.queryByRole('button', { name: /run/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('tab', { name: /runs/i })).not.toBeInTheDocument();
  });

  it('lets operators start a run and shows its log', async () => {
    const api = fakeApi({ me: vi.fn().mockResolvedValue(operator) });
    const user = userEvent.setup();
    renderWithTheme(<App api={api} statusPollMs={60_000} runPollMs={60_000} />);
    await user.click(await screen.findByRole('button', { name: /new run/i }));
    await user.click(await screen.findByRole('checkbox', { name: 'api' }));
    await user.click(screen.getByRole('button', { name: /start/i }));
    await waitFor(() => {
      expect(api.startRun).toHaveBeenCalledWith('local', 'deploy', ['api']);
    });
    expect(await screen.findByText(/deploying api/)).toBeInTheDocument();
  });

  it('shows an error alert when the API fails', async () => {
    const api = fakeApi({
      project: vi.fn().mockRejectedValue(new ApiError(502, 'Garden command failed')),
    });
    renderWithTheme(<App api={api} statusPollMs={60_000} runPollMs={60_000} />);
    expect(await screen.findByText('Garden command failed')).toBeInTheDocument();
  });

  it('switches environment', async () => {
    const api = fakeApi();
    const user = userEvent.setup();
    renderWithTheme(<App api={api} statusPollMs={60_000} runPollMs={60_000} />);
    await screen.findByTestId('graph');
    await user.click(screen.getByRole('radio', { name: 'gcp' }));
    await waitFor(() => {
      expect(api.actions).toHaveBeenCalledWith('gcp');
    });
  });
});
