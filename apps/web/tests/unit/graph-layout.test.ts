import { describe, expect, it } from 'vitest';
import { BLOCK_HEIGHT, BLOCK_WIDTH, layoutGraph } from '../../src/domain/graph-layout';
import { actions } from './fixtures';

/** W-U1 */
describe('layoutGraph', () => {
  it('places dependencies in earlier columns (longest path layering)', () => {
    const { blocks } = layoutGraph(actions);
    const x = (key: string) => blocks.find((b) => b.id === key)?.x ?? Number.NaN;
    expect(x('build.api')).toBeLessThan(x('deploy.api'));
    expect(x('deploy.api')).toBeLessThan(x('deploy.web'));
    expect(x('deploy.api')).toBeLessThan(x('test.api-smoke'));
    expect(x('deploy.web')).toBe(x('test.api-smoke'));
  });

  it('creates one connection per known dependency edge', () => {
    const { connections } = layoutGraph(actions);
    expect(connections).toHaveLength(3);
    expect(connections).toContainEqual(
      expect.objectContaining({ sourceBlockId: 'build.api', targetBlockId: 'deploy.api' }),
    );
  });

  it('never overlaps blocks', () => {
    const { blocks } = layoutGraph(actions);
    for (const a of blocks) {
      for (const b of blocks) {
        if (a === b) continue;
        const overlap =
          a.x < b.x + BLOCK_WIDTH &&
          b.x < a.x + BLOCK_WIDTH &&
          a.y < b.y + BLOCK_HEIGHT &&
          b.y < a.y + BLOCK_HEIGHT;
        expect(overlap, `${a.id} overlaps ${b.id}`).toBe(false);
      }
    }
  });

  it('is deterministic regardless of input order', () => {
    const a = layoutGraph(actions);
    const b = layoutGraph([...actions].reverse());
    expect(b.blocks.map((x) => [x.id, x.x, x.y]).sort()).toEqual(
      a.blocks.map((x) => [x.id, x.x, x.y]).sort(),
    );
  });

  it('tolerates unknown dependencies and cycles', () => {
    const cyclic = [
      { key: 'a', dependencies: ['b', 'missing.x'] },
      { key: 'b', dependencies: ['a'] },
    ];
    const { blocks, connections } = layoutGraph(cyclic);
    expect(blocks).toHaveLength(2);
    expect(connections.every((c) => c.sourceBlockId !== 'missing.x')).toBe(true);
  });

  it('handles an empty graph', () => {
    expect(layoutGraph([])).toEqual({ blocks: [], connections: [] });
  });
});
