import { describe, expect, it, vi } from 'vitest';
import { ApiError, describeError, request, withQuery } from './client';

describe('api client', () => {
  it('leaves out empty query values', () => {
    expect(withQuery('/api/v1/devices', { search: '', state: 'active', cursor: undefined, limit: 50 })).toBe(
      '/api/v1/devices?state=active&limit=50',
    );
  });

  it('sends JSON with the same-origin cookie and no stored credential', async () => {
    const fetchMock = vi.fn(async () => new Response(JSON.stringify({ ok: true }), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);
    await request('/api/v1/groups', { method: 'POST', body: { name: 'A' } });
    const [, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(init.credentials).toBe('same-origin');
    expect(init.headers).toEqual({ Accept: 'application/json', 'Content-Type': 'application/json' });
    expect(init.body).toBe('{"name":"A"}');
    expect(JSON.stringify(init.headers)).not.toMatch(/authorization|cookie/i);
  });

  it('turns an error body into ApiError with code and field', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(
      JSON.stringify({ code: 'invalid_value', message: 'x', field: 'reason', requestId: 'r' }), { status: 422 })));
    const failure = await request('/x').catch((e: unknown) => e);
    expect(failure).toBeInstanceOf(ApiError);
    expect((failure as ApiError).field).toBe('reason');
    expect(describeError(failure)).toBe('Invalid value: reason.');
  });

  it('reports an unreachable server as a network error', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('failed'); }));
    const failure = await request('/x').catch((e: unknown) => e);
    expect((failure as ApiError).code).toBe('network');
  });

  it('reads Retry-After of 429 limit_reached and names the waiting time (D-159)', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response(
      JSON.stringify({ code: 'limit_reached', message: 'x' }), { status: 429, headers: { 'Retry-After': '17' } })));
    const failure = await request('/x').catch((e: unknown) => e);
    expect((failure as ApiError).retryAfter).toBe(17);
    expect(describeError(failure)).toBe('Too many requests. Try again in 17 seconds.');
    expect(describeError(new ApiError(429, { code: 'limit_reached' }))).toBe('Too many requests. Try again later.');
  });

  it('explains verification_required and a refused code', () => {
    expect(describeError(new ApiError(403, { code: 'verification_required' }))).toMatch(/authenticator app/);
    expect(describeError(new ApiError(401, { code: 'code_refused' }))).toMatch(/not accepted/);
  });
});
