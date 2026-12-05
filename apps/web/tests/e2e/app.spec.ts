import { expect, test, type Page, type Route } from '@playwright/test';

/** W-E1 · critical path against a mocked API: load → graph + table → operator starts a deploy → log shown. */
const actions = [
  {
    key: 'build.api',
    kind: 'Build',
    name: 'api',
    type: 'container',
    disabled: false,
    dependencies: [],
    dependents: ['deploy.api'],
  },
  {
    key: 'deploy.api',
    kind: 'Deploy',
    name: 'api',
    type: 'kubernetes',
    disabled: false,
    dependencies: ['build.api'],
    dependents: ['deploy.web'],
  },
  {
    key: 'deploy.web',
    kind: 'Deploy',
    name: 'web',
    type: 'kubernetes',
    disabled: false,
    dependencies: ['deploy.api'],
    dependents: [],
  },
];
const runId = '2f1c1c3e-0000-4000-8000-000000000001';
const run = {
  id: runId,
  environment: 'local',
  command: 'deploy',
  actions: ['api'],
  state: 'succeeded',
  requestedBy: 'operator@example.com',
  createdAt: '2026-12-05T12:00:00Z',
  startedAt: '2026-12-05T12:00:01Z',
  finishedAt: '2026-12-05T12:00:09Z',
  exitCode: 0,
  log: 'deploying api\n<script>window.__pwned=1</script>\ndone\n',
  logTruncated: false,
};

async function mockApi(page: Page, csrfSeen: string[]): Promise<void> {
  const json = (route: Route, body: unknown, status = 200) =>
    route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
  await page
    .context()
    .addCookies([{ name: 'XSRF-TOKEN', value: 'e2e-token', url: 'http://127.0.0.1:4173' }]);
  await page.route('**/api/v1/**', async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname;
    if (path === '/api/v1/me')
      return json(route, { principal: 'operator@example.com', roles: ['VIEWER', 'OPERATOR'] });
    if (path === '/api/v1/project')
      return json(route, { name: 'garden-ui', environments: ['local', 'gcp'] });
    if (path === '/api/v1/environments/local/actions')
      return json(route, { environment: 'local', actions });
    if (path === '/api/v1/environments/local/status')
      return json(route, {
        environment: 'local',
        fetchedAt: '2026-12-05T12:00:00Z',
        statuses: actions.map((a) => ({ key: a.key, state: 'ready' })),
      });
    if (path === '/api/v1/environments/local/runs' && route.request().method() === 'POST') {
      csrfSeen.push(route.request().headers()['x-xsrf-token'] ?? '');
      return json(route, run, 202);
    }
    if (path === '/api/v1/runs') return json(route, { runs: [run] });
    if (path === `/api/v1/runs/${runId}`) return json(route, run);
    return json(route, { title: 'Not Found', status: 404 }, 404);
  });
}

test('operator sees the graph and table and starts a deploy', async ({ page }) => {
  const csrfSeen: string[] = [];
  await mockApi(page, csrfSeen);
  await page.goto('/');

  await expect(page.getByRole('heading', { name: 'garden-ui' })).toBeVisible();
  await expect(page.getByRole('img', { name: /action graph with 3 actions/i })).toBeVisible();
  await expect(page.locator('.action-graph canvas').first()).toBeVisible();

  await page.getByRole('tab', { name: 'Actions' }).click();
  await expect(page.getByRole('rowheader', { name: 'deploy.web' })).toBeVisible();

  await page.getByRole('button', { name: 'New run' }).click();
  await page.getByRole('checkbox', { name: 'api' }).check();
  await page.getByRole('button', { name: 'Start' }).click();

  await expect(page.getByLabel('Run log')).toContainText('deploying api');
  await expect(page.getByLabel('Run log')).toContainText('<script>');
  expect(
    await page.evaluate(() => (globalThis as unknown as { __pwned?: number }).__pwned),
  ).toBeUndefined();
  expect(csrfSeen).toEqual(['e2e-token']);
});
