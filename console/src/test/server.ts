import { vi } from 'vitest';
import type { Device, DeviceDetails, Group, Me } from '../api/types';

/**
 * A recording stand-in for the server in unit tests only: each handler answers one "METHOD /path" with the status and
 * body of the contract in api/openapi.yaml. Unmatched requests fail the test loudly.
 */
export interface Call {
  method: string;
  path: string;
  query: URLSearchParams;
  body: unknown;
}

type Answer = { status: number; body?: unknown };
type Handler = (call: Call) => Answer | Promise<Answer>;

/** Answers every test gets unless it names its own: the frame asks for the service state (map 18.10, 18.11). */
const DEFAULTS: Record<string, Answer> = {
  'GET /api/v1/service-state': { status: 200, body: { maintenance: null, disabledFeatures: [] } },
  'GET /api/v1/public-settings': { status: 200, body: { support: { name: null, email: null, phone: null, link: null }, defaultLanguage: 'uz' } },
  // The profile page reads the own second factor (FR-IAM-006).
  'GET /api/v1/me/factor': { status: 200, body: { registered: true, confirmedAt: '2026-12-20T09:00:00Z', recoveryCodesLeft: 10 } },
  // D-243: the own address is verified, so no banner asks for a code.
  'GET /api/v1/me/email-verification': { status: 200, body: { verified: true, verifiedAt: '2026-12-20T09:00:00Z', emailAvailable: true, codeSentAt: null, codeExpiresAt: null } },
  // Map 6.4: no Windows installer uploaded, unless a test names one.
  'GET /api/v1/agent-installer': { status: 404, body: { code: 'not_found', message: 'not_found', field: null, requestId: 'r-1' } },
  'GET /api/v1/agent-installers': { status: 200, body: { items: [], partSize: 2 } },
  // Map 8.13, 8.14 (D-261, D-262): the DNS filter is off and nothing was blocked, unless a test says so.
  'GET /api/v1/web-filter-settings': { status: 200, body: { dnsFilter: false, revision: 0, changedAt: null, changedByName: null } },
  'GET /api/v1/room-conditions': { status: 200, body: { items: [], limits: { co2Warning: 1000, co2Critical: 1500, temperatureMin: 18, temperatureMax: 26, humidityMin: 30, humidityMax: 60, revision: 0, changedAt: null, changedByName: null } } },
  'GET /api/v1/room-alerts': { status: 200, body: { items: [] } },
  'GET /api/v1/room-counts': { status: 200, body: { from: '2026-12-22', to: '2026-12-28', byDay: [], byRoom: [] } },
  'GET /api/v1/room-sensors': { status: 200, body: { items: [] } },
  'GET /api/v1/bell-settings': { status: 200, body: { enabled: false, atStart: true, atEnd: true, warningMinutes: 0, sound: 'chime', devices: [], revision: 0, changedAt: null, changedByName: null } },
  'GET /api/v1/site-categories': { status: 200, body: { items: [], attribution: 'UT1' } },
  'GET /api/v1/web-blocks': { status: 200, body: { days: 7, dnsFilter: false, total: 0, devices: 0, byDay: [], byRuleSet: [], byRoom: [] } },
};

/** Defaults for any id: no setting results yet (FR-POL-004, D-240). */
const PATTERN_DEFAULTS: [RegExp, Answer][] = [
  // FR-IAM-009/4: no second reset waits.
  [/^GET \/api\/v1\/users\/[^/]+\/pending-reset$/, { status: 200, body: { pending: null } }],
  [/^GET \/api\/v1\/devices\/[^/]+\/setting-results$/, { status: 200, body: { items: [] } }],
  // Map 6.15 (D-267): no removal code open.
  [/^GET \/api\/v1\/devices\/[^/]+\/removal-code$/, { status: 200, body: { open: false, expiresAt: null, createdAt: null, createdByName: null } }],
  // Map 23.2: no disk history yet.
  [/^GET \/api\/v1\/devices\/[^/]+\/disk-history$/, { status: 200, body: { disks: [] } }],
  [/^GET \/api\/v1\/policies\/[^/]+\/results$/, { status: 200, body: { currentVersion: 1, items: [], nextCursor: null } }],
];

export function fakeServer(handlers: Record<string, Handler | Answer>) {
  const calls: Call[] = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = new URL(String(input), 'https://localhost:8443');
    const method = init?.method ?? 'GET';
    const call: Call = {
      method,
      path: url.pathname,
      query: url.searchParams,
      body: init?.body ? JSON.parse(String(init.body)) : undefined,
    };
    calls.push(call);
    const key = `${method} ${url.pathname}`;
    const handler = handlers[key] ?? DEFAULTS[key] ?? PATTERN_DEFAULTS.find(([pattern]) => pattern.test(key))?.[1];
    if (!handler) throw new Error(`unexpected request ${method} ${url.pathname}${url.search}`);
    const answer = typeof handler === 'function' ? await handler(call) : handler;
    return new Response(answer.body === undefined ? null : JSON.stringify(answer.body), {
      status: answer.status,
      headers: { 'Content-Type': 'application/json' },
    });
  });
  vi.stubGlobal('fetch', fetchMock);
  return {
    calls,
    set(key: string, handler: Handler | Answer) {
      handlers[key] = handler;
    },
    callsTo(key: string) {
      const [method, path] = key.split(' ');
      return calls.filter((c) => c.method === method && c.path === path);
    },
  };
}

export const error = (status: number, code: string, field: string | null = null): Answer => ({
  status,
  body: { code, message: code, field, requestId: 'r-1' },
});

export const IT_ADMIN = ['audit.read', 'device.enroll', 'device.manage', 'device.read', 'group.manage', 'policy.manage', 'policy.read'];
export const READ_ONLY = ['device.read', 'policy.read'];

export function me(permissions: string[] = IT_ADMIN, role = 'it_administrator'): Me {
  return {
    user: { id: 'u-1', name: 'Aziza Admin', email: 'aziza@example.org' },
    organization: { id: 'o-1', name: 'School 7', signInName: 'school-7' },
    role,
    permissions,
    sessionEndsAt: '2026-12-25T12:00:00Z',
    notices: [],
  };
}

export const SERVER_TIME = '2026-12-25T10:00:00Z';

export function device(overrides: Partial<Device> = {}): Device {
  return {
    id: 'd-1',
    name: 'Lab-PC-01',
    os: 'linux',
    connection: 'online',
    stale: false,
    lastSeen: '2026-12-25T09:59:00Z',
    state: 'active',
    agentVersion: '1.0.0',
    ...overrides,
  };
}

export function details(overrides: Partial<DeviceDetails> = {}): DeviceDetails {
  return {
    ...device(),
    osVersion: '24.04',
    ownership: 'corporate',
    groups: [],
    keyProtection: null,
    suspectedCopy: false,
    possibleEarlierDevice: null,
    createdAt: '2026-12-01T08:00:00Z',
    activatedAt: '2026-12-01T08:05:00Z',
    revokedAt: null,
    retirementRequestedAt: null,
    retiredAt: null,
    removalConfirmed: null,
    revision: 3,
    credential: null,
    ...overrides,
  };
}

export function group(overrides: Partial<Group> = {}): Group {
  return { id: 'g-1', name: 'Room 101', deviceCount: 0, policies: [], revision: 1, ...overrides };
}

export const page = <T>(items: T[], nextCursor: string | null = null) => ({
  status: 200,
  body: { items, nextCursor, serverTime: SERVER_TIME },
});
