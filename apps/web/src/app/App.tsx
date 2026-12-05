import {
  Alert,
  Button,
  Label,
  Loader,
  SegmentedRadioGroup,
  Tab,
  TabList,
  TabPanel,
  TabProvider,
  Text,
} from '@gravity-ui/uikit';
import { lazy, Suspense, useCallback, useEffect, useState } from 'react';
import { ApiError, type ApiClient } from '../api/client';
import type {
  Action,
  ActionStatus,
  Me,
  Project,
  Run,
  RunCommand,
  RunState,
  RunSummary,
} from '../api/schemas';
import { DataTable, type Column } from '../components/DataTable';
import { ActionsTable } from '../features/actions/ActionsTable';
import { RunDialog } from '../features/runs/RunDialog';
import { RunLog } from '../features/runs/RunLog';
import { usePolling } from '../hooks/usePolling';

const ActionGraph = lazy(() =>
  import('../features/graph/ActionGraph').then((m) => ({ default: m.ActionGraph })),
);

const NO_ACTIONS: Action[] = [];
const NO_STATUSES: ActionStatus[] = [];
const TERMINAL: readonly RunState[] = ['succeeded', 'failed', 'timed_out'];
const RUN_THEME: Record<RunState, 'info' | 'normal' | 'success' | 'danger' | 'warning'> = {
  queued: 'normal',
  running: 'info',
  succeeded: 'success',
  failed: 'danger',
  timed_out: 'warning',
};

const runColumns: Column<RunSummary>[] = [
  { id: 'createdAt', name: 'Created', render: (r) => new Date(r.createdAt).toLocaleString() },
  { id: 'environment', name: 'Env', render: (r) => r.environment },
  { id: 'command', name: 'Command', render: (r) => r.command },
  { id: 'actions', name: 'Actions', render: (r) => r.actions.join(', ') },
  {
    id: 'state',
    name: 'State',
    render: (r) => <Label theme={RUN_THEME[r.state]}>{r.state.replace('_', ' ')}</Label>,
  },
  { id: 'requestedBy', name: 'By', render: (r) => r.requestedBy },
];

function messageOf(e: unknown): string {
  if (e instanceof ApiError) return e.message;
  return 'Unexpected error';
}

export interface AppProps {
  api: ApiClient;
  statusPollMs: number;
  runPollMs: number;
}

export function App({ api, statusPollMs, runPollMs }: AppProps) {
  const [me, setMe] = useState<Me | null>(null);
  const [project, setProject] = useState<Project | null>(null);
  const [environment, setEnvironment] = useState<string | null>(null);
  const [actionsOf, setActionsOf] = useState<{ environment: string; actions: Action[] } | null>(
    null,
  );
  const [statusesOf, setStatusesOf] = useState<{
    environment: string;
    statuses: ActionStatus[];
  } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [tab, setTab] = useState('graph');
  const [dialogOpen, setDialogOpen] = useState(false);
  const [dialogKey, setDialogKey] = useState(0);
  const [runs, setRuns] = useState<RunSummary[]>([]);
  const [currentRun, setCurrentRun] = useState<Run | null>(null);

  const isOperator = me?.roles.includes('OPERATOR') ?? false;
  const actions =
    actionsOf !== null && actionsOf.environment === environment ? actionsOf.actions : NO_ACTIONS;
  const statuses =
    statusesOf !== null && statusesOf.environment === environment
      ? statusesOf.statuses
      : NO_STATUSES;

  useEffect(() => {
    let cancelled = false;
    Promise.all([api.me(), api.project()])
      .then(([principal, proj]) => {
        if (cancelled) return;
        setMe(principal);
        setProject(proj);
        setEnvironment(proj.environments[0] ?? null);
      })
      .catch((e: unknown) => {
        if (!cancelled) setError(messageOf(e));
      });
    return () => {
      cancelled = true;
    };
  }, [api]);

  useEffect(() => {
    if (environment === null) return undefined;
    let cancelled = false;
    api
      .actions(environment)
      .then((list) => {
        if (!cancelled) setActionsOf({ environment, actions: list.actions });
      })
      .catch((e: unknown) => {
        if (!cancelled) setError(messageOf(e));
      });
    return () => {
      cancelled = true;
    };
  }, [api, environment]);

  const pollStatuses = useCallback(async () => {
    if (environment === null) return;
    try {
      const list = await api.statuses(environment);
      setStatusesOf({ environment, statuses: list.statuses });
    } catch (e) {
      setError(messageOf(e));
    }
  }, [api, environment]);
  usePolling(pollStatuses, statusPollMs, environment !== null);

  const pollRuns = useCallback(async () => {
    try {
      setRuns((await api.runs(20)).runs);
    } catch (e) {
      setError(messageOf(e));
    }
  }, [api]);
  usePolling(pollRuns, runPollMs, isOperator && tab === 'runs');

  const currentRunId = currentRun?.id;
  const currentRunActive = currentRun !== null && !TERMINAL.includes(currentRun.state);
  const pollCurrentRun = useCallback(async () => {
    if (currentRunId === undefined) return;
    try {
      setCurrentRun(await api.run(currentRunId));
    } catch (e) {
      setError(messageOf(e));
    }
  }, [api, currentRunId]);
  usePolling(pollCurrentRun, runPollMs, currentRunActive);

  const startRun = async (command: RunCommand, names: string[]) => {
    if (environment === null) return;
    const created = await api.startRun(environment, command, names);
    setCurrentRun(created);
    setDialogOpen(false);
    setTab('runs');
  };

  const selectRun = (summary: RunSummary) => {
    api
      .run(summary.id)
      .then(setCurrentRun)
      .catch((e: unknown) => {
        setError(messageOf(e));
      });
  };

  return (
    <div className="app">
      <header className="app__header">
        <Text variant="header-1" as="h1">
          {project?.name ?? 'Garden UI'}
        </Text>
        {project !== null && environment !== null && (
          <SegmentedRadioGroup
            name="environment"
            aria-label="Environment"
            value={environment}
            onUpdate={setEnvironment}
            options={project.environments.map((env) => ({ value: env, content: env }))}
          />
        )}
        <div className="app__spacer" />
        {me !== null && (
          <Text color="secondary" className="app__principal">
            {me.principal}
          </Text>
        )}
        {isOperator && (
          <Button
            view="action"
            disabled={environment === null}
            onClick={() => {
              setDialogKey((k) => k + 1);
              setDialogOpen(true);
            }}
          >
            New run
          </Button>
        )}
      </header>

      {error !== null && (
        <Alert
          theme="danger"
          title="Request failed"
          message={error}
          onClose={() => {
            setError(null);
          }}
        />
      )}

      {project === null && error === null && <Loader size="l" className="app__loader" />}

      {project !== null && (
        <TabProvider value={tab} onUpdate={setTab}>
          <TabList className="app__tabs">
            <Tab value="graph">Graph</Tab>
            <Tab value="actions">Actions</Tab>
            {isOperator && <Tab value="runs">Runs</Tab>}
          </TabList>
          <TabPanel value="graph" className="app__panel">
            {tab === 'graph' && (
              <Suspense fallback={<Loader size="m" />}>
                <ActionGraph actions={actions} statuses={statuses} />
              </Suspense>
            )}
          </TabPanel>
          <TabPanel value="actions" className="app__panel">
            {tab === 'actions' && <ActionsTable actions={actions} statuses={statuses} />}
          </TabPanel>
          {isOperator && (
            <TabPanel value="runs" className="app__panel">
              {tab === 'runs' && (
                <div className="app__runs">
                  {currentRun !== null && (
                    <section aria-label="Selected run" className="app__run">
                      <Text variant="subheader-2" as="h2">
                        {currentRun.command} {currentRun.actions.join(', ')} ·{' '}
                        {currentRun.environment}{' '}
                        <Label theme={RUN_THEME[currentRun.state]}>
                          {currentRun.state.replace('_', ' ')}
                        </Label>
                      </Text>
                      <RunLog text={currentRun.log} truncated={currentRun.logTruncated} />
                    </section>
                  )}
                  <DataTable
                    label="Recent runs"
                    rows={runs}
                    columns={runColumns}
                    rowKey={(r) => r.id}
                    emptyMessage="No runs yet"
                    onRowClick={selectRun}
                  />
                </div>
              )}
            </TabPanel>
          )}
        </TabProvider>
      )}

      {isOperator && (
        <RunDialog
          key={dialogKey}
          open={dialogOpen}
          actions={actions}
          onClose={() => {
            setDialogOpen(false);
          }}
          onSubmit={startRun}
        />
      )}
    </div>
  );
}
