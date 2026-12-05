import type { Action, ActionList, Me, Project, Run, StatusList } from '../../src/api/schemas';

export const project: Project = { name: 'garden-ui', environments: ['local', 'gcp'] };
export const viewer: Me = { principal: 'viewer@example.com', roles: ['VIEWER'] };
export const operator: Me = { principal: 'operator@example.com', roles: ['VIEWER', 'OPERATOR'] };

export const actions: Action[] = [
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
    dependents: ['deploy.web', 'test.api-smoke'],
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
  {
    key: 'deploy.edge',
    kind: 'Deploy',
    name: 'edge',
    type: 'kubernetes',
    disabled: true,
    dependencies: [],
    dependents: [],
  },
  {
    key: 'test.api-smoke',
    kind: 'Test',
    name: 'api-smoke',
    type: 'exec',
    disabled: false,
    dependencies: ['deploy.api'],
    dependents: [],
  },
];
export const actionList: ActionList = { environment: 'local', actions };
export const statusList: StatusList = {
  environment: 'local',
  fetchedAt: '2026-12-05T12:00:00Z',
  statuses: [
    { key: 'build.api', state: 'ready' },
    { key: 'deploy.api', state: 'processing' },
    { key: 'test.api-smoke', state: 'failed' },
  ],
};
export const run: Run = {
  id: '2f1c1c3e-0000-4000-8000-000000000001',
  environment: 'local',
  command: 'deploy',
  actions: ['api'],
  state: 'succeeded',
  requestedBy: 'operator@example.com',
  createdAt: '2026-12-05T12:00:00Z',
  startedAt: '2026-12-05T12:00:01Z',
  finishedAt: '2026-12-05T12:00:09Z',
  exitCode: 0,
  log: 'deploying api\ndone\n',
  logTruncated: false,
};
