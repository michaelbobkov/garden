// A-P1 · k6 smoke for the api hot paths (cached Garden reads).
// Runs against the api container with APP_AUTH_MODE=none and the exec-only smoke project.
import http from 'k6/http';
import { check, sleep } from 'k6';

const BASE = __ENV.BASE_URL || 'http://127.0.0.1:8080';
const ENV = __ENV.GARDEN_ENV || 'local';
const PATHS = ['/api/v1/project', `/api/v1/environments/${ENV}/actions`, `/api/v1/environments/${ENV}/status`];

export const options = {
  scenarios: {
    reads: { executor: 'constant-vus', vus: 10, duration: '30s', startTime: '0s' },
  },
  thresholds: {
    http_req_failed: ['rate==0'],
    'http_req_duration{phase:steady}': ['p(95)<50'],
    checks: ['rate==1'],
  },
};

// Warm the caches once (cold Garden CLI calls take ~1-2 s and are not what this test measures).
export function setup() {
  for (const p of PATHS) {
    const res = http.get(`${BASE}${p}`, { timeout: '180s', tags: { phase: 'warmup' } });
    if (res.status !== 200) throw new Error(`warm-up ${p} -> ${res.status}`);
  }
}

export default function () {
  for (const p of PATHS) {
    const res = http.get(`${BASE}${p}`, { tags: { phase: 'steady' } });
    check(res, {
      'status 200': (r) => r.status === 200,
      'json body': (r) => (r.headers['Content-Type'] || '').startsWith('application/json'),
    });
  }
  sleep(0.1);
}
