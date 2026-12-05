import { Label } from '@gravity-ui/uikit';
import type { Action, ActionState, ActionStatus } from '../../api/schemas';
import { DataTable, type Column } from '../../components/DataTable';
import { stateLabel, stateTheme } from '../../domain/action-state';

interface Row {
  key: string;
  kind: string;
  type: string;
  disabled: boolean;
  state: ActionState;
  dependencies: string;
}

const columns: Column<Row>[] = [
  { id: 'key', name: 'Action', render: (row) => row.key },
  { id: 'kind', name: 'Kind', render: (row) => row.kind },
  { id: 'type', name: 'Type', render: (row) => row.type },
  {
    id: 'state',
    name: 'State',
    render: (row) =>
      row.disabled ? (
        <Label theme="clear">disabled</Label>
      ) : (
        <Label theme={stateTheme(row.state)}>{stateLabel(row.state)}</Label>
      ),
  },
  { id: 'dependencies', name: 'Depends on', render: (row) => row.dependencies || '—' },
];

export interface ActionsTableProps {
  actions: readonly Action[];
  statuses: readonly ActionStatus[];
}

export function ActionsTable({ actions, statuses }: ActionsTableProps) {
  const stateByKey = new Map(statuses.map((s) => [s.key, s.state]));
  const rows: Row[] = [...actions]
    .sort((a, b) => a.key.localeCompare(b.key))
    .map((a) => ({
      key: a.key,
      kind: a.kind,
      type: a.type,
      disabled: a.disabled,
      state: stateByKey.get(a.key) ?? 'unknown',
      dependencies: a.dependencies.join(', '),
    }));
  return (
    <DataTable
      label="Actions"
      rows={rows}
      columns={columns}
      rowKey={(row) => row.key}
      emptyMessage="No actions in this environment"
    />
  );
}
