/**
 * W-P1 bundle budget gate. Reads the Vite manifest and checks gzip sizes:
 *  - initial JS: the entry chunk plus everything it imports statically;
 *  - graph chunk: the lazily loaded ActionGraph chunk plus its static imports that are not already initial.
 */
import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { gzipSync } from 'node:zlib';

interface ManifestChunk {
  file: string;
  isEntry?: boolean;
  imports?: string[];
  dynamicImports?: string[];
  src?: string;
}

const KB = 1024;
const BUDGET_INITIAL = 350 * KB;
const BUDGET_GRAPH = 250 * KB;
const dist = join(import.meta.dirname, '..', 'dist');
const manifest = JSON.parse(readFileSync(join(dist, '.vite', 'manifest.json'), 'utf8')) as Record<
  string,
  ManifestChunk
>;

function closure(start: string): Set<string> {
  const seen = new Set<string>();
  const stack = [start];
  while (stack.length > 0) {
    const key = stack.pop();
    if (key === undefined || seen.has(key)) continue;
    seen.add(key);
    stack.push(...(manifest[key]?.imports ?? []));
  }
  return seen;
}

function gzipBytes(keys: Iterable<string>): number {
  let total = 0;
  for (const key of keys) {
    const chunk = manifest[key];
    if (chunk?.file.endsWith('.js')) total += gzipSync(readFileSync(join(dist, chunk.file))).length;
  }
  return total;
}

const entry = Object.keys(manifest).find((k) => manifest[k]?.isEntry === true);
const graphKey = Object.keys(manifest).find((k) => k.includes('features/graph/ActionGraph'));
if (entry === undefined || graphKey === undefined) {
  console.error('bundle-check: entry or ActionGraph chunk not found in manifest');
  process.exit(1);
}

const initial = closure(entry);
const graph = [...closure(graphKey)].filter((k) => !initial.has(k));
const initialSize = gzipBytes(initial);
const graphSize = gzipBytes(graph);
const fmt = (n: number) => `${(n / KB).toFixed(1)} KB`;

console.log(`initial JS (gzip): ${fmt(initialSize)} / budget ${fmt(BUDGET_INITIAL)}`);
console.log(`graph chunk (gzip): ${fmt(graphSize)} / budget ${fmt(BUDGET_GRAPH)}`);
if (initialSize > BUDGET_INITIAL || graphSize > BUDGET_GRAPH) {
  console.error('bundle-check: budget exceeded');
  process.exit(1);
}
