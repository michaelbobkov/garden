import { ECanDrag, type TBlock } from '@gravity-ui/graph';
import { GraphBlock, GraphCanvas, useGraph } from '@gravity-ui/graph/react';
import { Label, Text } from '@gravity-ui/uikit';
import { useCallback, useEffect } from 'react';
import type { Action, ActionState, ActionStatus } from '../../api/schemas';
import { stateLabel, stateTheme } from '../../domain/action-state';
import { layoutGraph } from '../../domain/graph-layout';

interface BlockMeta extends Record<string, unknown> {
  kind: string;
  type: string;
  state: ActionState;
  disabled: boolean;
}

type ActionBlock = TBlock<BlockMeta>;

export interface ActionGraphProps {
  actions: readonly Action[];
  statuses: readonly ActionStatus[];
}

/** Read-only DAG of the Garden actions; edges run from dependency to dependent. */
export function ActionGraph({ actions, statuses }: ActionGraphProps) {
  const { graph, setEntities, start, zoomTo } = useGraph({
    settings: {
      canDragCamera: true,
      canZoomCamera: true,
      canDrag: ECanDrag.NONE,
      canCreateNewConnections: false,
      useBezierConnections: true,
      bezierConnectionDirection: 'horizontal',
      showConnectionArrows: true,
    },
  });

  useEffect(() => {
    const stateByKey = new Map(statuses.map((s) => [s.key, s.state]));
    const byKey = new Map(actions.map((a) => [a.key, a]));
    const layout = layoutGraph(actions);
    const blocks: ActionBlock[] = layout.blocks.map((b) => {
      const action = byKey.get(b.id);
      return {
        ...b,
        is: 'Block',
        name: b.id,
        selected: false,
        anchors: [],
        meta: {
          kind: action?.kind ?? '',
          type: action?.type ?? '',
          state: stateByKey.get(b.id) ?? 'unknown',
          disabled: action?.disabled ?? false,
        },
      };
    });
    setEntities({ blocks, connections: layout.connections });
    start();
    if (blocks.length > 0) zoomTo('center', { padding: 48 });
  }, [actions, statuses, setEntities, start, zoomTo]);

  const renderBlock = useCallback((g: typeof graph, block: TBlock) => {
    const meta = block.meta as BlockMeta | undefined;
    return (
      <GraphBlock graph={g} block={block} className="action-block">
        <Text variant="subheader-1" ellipsis>
          {block.name}
        </Text>
        <Text color="secondary" variant="caption-2">
          {meta?.type ?? ''}
        </Text>
        {meta?.disabled ? (
          <Label theme="clear">disabled</Label>
        ) : (
          <Label theme={stateTheme(meta?.state ?? 'unknown')}>
            {stateLabel(meta?.state ?? 'unknown')}
          </Label>
        )}
      </GraphBlock>
    );
  }, []);

  return (
    <div
      className="action-graph"
      role="img"
      aria-label={`Action graph with ${String(actions.length)} actions`}
    >
      <GraphCanvas graph={graph} renderBlock={renderBlock} />
    </div>
  );
}

export default ActionGraph;
