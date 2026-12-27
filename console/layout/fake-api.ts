import type { Page, Route } from '@playwright/test';

/** Every permission the console knows, so every menu item and page is shown. */
const ALL = ['audit.read', 'device.enroll', 'device.manage', 'device.read', 'group.manage', 'policy.manage', 'policy.read',
  'user.manage'];

const ME = {
  user: { id: 'u-1', name: 'Gulnora Abdurahmonova-Karimova', email: 'gulnora.abdurahmonova@maktab-7.uz' },
  organization: { id: 'o-1', name: "Toshkent shahar 7-sonli ixtisoslashtirilgan maktab", signInName: 'maktab-7' },
  role: 'it_administrator',
  permissions: ALL,
  sessionEndsAt: '2099-01-01T00:00:00Z',
  notices: [],
};

const NOW = '2026-12-27T10:00:00Z';

/** Pages whose answer is not a plain list get an empty answer of their own shape (api/types.ts). */
const SHAPES: Record<string, unknown> = {
  '/api/v1/alerts': { items: [], fresh: 0 },
  '/api/v1/alert-settings': { disabledKinds: [], escalateAfterMinutes: 0, revision: 1, kinds: ['offline', 'disk_low'] },
  '/api/v1/me/alert-preferences': { mutedKinds: [], email: true, emailAvailable: true },
  '/api/v1/monitoring': {
    serverTime: NOW, items: [],
    summary: { total: 0, connections: { online: 0, offline: 0, never_connected: 0 }, withIssues: 0, critical: 0, issues: {} },
  },
  '/api/v1/site-rule-levels': { organization: null, branches: [], groups: [], devices: [] },
  '/api/v1/site-rule-compliance': { serverTime: NOW, total: 0, summary: { current: 0, outdated: 0, waiting: 0, unsigned: 0 }, items: [] },
  '/api/v1/roles': {
    builtIn: [
      { role: 'owner', permissions: ['user.manage', 'device.read'], grantable: true },
      { role: 'it_administrator', permissions: ['device.read', 'device.manage'], grantable: true },
      { role: 'read_only_operator', permissions: ['device.read'], grantable: true },
    ],
    custom: [], permissionCodes: ['device.read', 'device.manage', 'user.manage'],
  },
  '/api/v1/security-events': { days: 7, since: NOW, counts: {}, recent: [] },
  '/api/v1/api-tokens': { items: [], permissions: ['device.read'] },
  '/api/v1/api-description': { info: { title: 'ClassGuard API', version: '1' }, paths: {} },
};

/**
 * Answers for the console's API calls: the signed-in user, and an empty list for everything else. Pages are drawn
 * in their empty state, with their headers, filters and forms, which is where long translated texts meet the layout.
 */
export async function fakeApi(page: Page, signedIn = true) {
  await page.route('**/api/**', async (route: Route) => {
    const url = new URL(route.request().url());
    const json = (status: number, body: unknown) =>
      route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) });
    if (url.pathname === '/api/v1/me') {
      return signedIn ? json(200, ME) : json(401, { code: 'session_missing', message: 'no session', field: null, requestId: 'r' });
    }
    if (url.pathname === '/api/v1/service-state') return json(200, { maintenance: null, disabledFeatures: [] });
    const shaped = SHAPES[url.pathname];
    if (shaped) return json(200, shaped);
    if (route.request().method() !== 'GET') return json(400, { code: 'invalid_value', message: 'x', field: null, requestId: 'r' });
    return json(200, { items: [], nextCursor: null, serverTime: '2026-12-27T10:00:00Z', total: 0 });
  });
}
