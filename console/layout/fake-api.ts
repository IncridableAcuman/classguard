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
    if (route.request().method() !== 'GET') return json(400, { code: 'invalid_value', message: 'x', field: null, requestId: 'r' });
    return json(200, { items: [], nextCursor: null, serverTime: '2026-12-27T10:00:00Z', total: 0 });
  });
}
