/**
 * Pure layered layout for the action DAG: column = longest dependency path from a root,
 * rows sorted by key. Deterministic, tolerant to cycles and unknown dependencies.
 */
export const BLOCK_WIDTH = 220;
export const BLOCK_HEIGHT = 96;
export const GAP_X = 120;
export const GAP_Y = 40;

export interface LayoutInput {
  key: string;
  dependencies: readonly string[];
}

export interface LayoutBlock {
  id: string;
  x: number;
  y: number;
  width: number;
  height: number;
}

export interface LayoutConnection {
  id: string;
  sourceBlockId: string;
  targetBlockId: string;
}

export interface Layout {
  blocks: LayoutBlock[];
  connections: LayoutConnection[];
}

export function layoutGraph(nodes: readonly LayoutInput[]): Layout {
  const byKey = new Map(nodes.map((n) => [n.key, n]));
  const depth = new Map<string, number>();
  const visiting = new Set<string>();

  const depthOf = (key: string): number => {
    const known = depth.get(key);
    if (known !== undefined) return known;
    if (visiting.has(key)) return 0; // cycle: break it
    visiting.add(key);
    const deps = (byKey.get(key)?.dependencies ?? []).filter((d) => d !== key && byKey.has(d));
    const d = deps.length === 0 ? 0 : 1 + Math.max(...deps.map(depthOf));
    visiting.delete(key);
    depth.set(key, d);
    return d;
  };

  const keys = [...byKey.keys()].sort();
  const columns = new Map<number, string[]>();
  for (const key of keys) {
    const col = depthOf(key);
    columns.set(col, [...(columns.get(col) ?? []), key]);
  }

  const blocks: LayoutBlock[] = [];
  for (const [col, members] of [...columns.entries()].sort((a, b) => a[0] - b[0])) {
    members.forEach((id, row) => {
      blocks.push({
        id,
        x: col * (BLOCK_WIDTH + GAP_X),
        y: row * (BLOCK_HEIGHT + GAP_Y),
        width: BLOCK_WIDTH,
        height: BLOCK_HEIGHT,
      });
    });
  }

  const connections: LayoutConnection[] = [];
  for (const key of keys) {
    for (const dep of byKey.get(key)?.dependencies ?? []) {
      if (dep !== key && byKey.has(dep)) {
        connections.push({ id: `${dep}->${key}`, sourceBlockId: dep, targetBlockId: key });
      }
    }
  }
  return { blocks, connections };
}
