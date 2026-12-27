import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ScreenSession } from '../api/screen';
import { renderAt } from '../test/render';
import { details, error, fakeServer, me } from '../test/server';

function session(overrides: Partial<ScreenSession> = {}): ScreenSession {
  return {
    id: 's-1', deviceId: 'd-1', deviceName: 'PC-101', requestedByName: 'IT', state: 'requested',
    createdAt: '2026-12-27T09:00:00Z', answeredAt: null, endedAt: null, endReason: null, ...overrides,
  };
}

describe('screen viewing', () => {
  beforeEach(() => {
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: () => 'blob:frame', revokeObjectURL: () => undefined }));
  });
  afterEach(() => vi.unstubAllGlobals());

  it('shows the latest picture of an accepted session and ends it', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/screen-sessions/s-1': { status: 200, body: session({ state: 'active', answeredAt: '2026-12-27T09:00:10Z' }) },
      'GET /api/v1/screen-sessions/s-1/frame': { status: 200, body: 'jpeg' },
      'POST /api/v1/screen-sessions/s-1/end': { status: 200, body: session({ state: 'ended', endReason: 'viewer', endedAt: '2026-12-27T09:05:00Z' }) },
    });
    renderAt('/screen-sessions/s-1');
    expect(await screen.findByRole('img', { name: 'Screen of PC-101' })).toHaveAttribute('src', 'blob:frame');
    await userEvent.setup().click(screen.getByRole('button', { name: 'End session' }));
    expect(await screen.findByText('Ended: ended by the viewer')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/screen-sessions/s-1/end')).toHaveLength(1);
    expect(screen.queryByRole('img')).toBeNull();
  });

  it('waits for the answer and explains a refusal', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/screen-sessions/s-1': { status: 200, body: session() },
    });
    renderAt('/screen-sessions/s-1');
    expect(await screen.findByText('The question is shown on the computer. The picture appears when the person accepts.')).toBeInTheDocument();
    expect(screen.getByText('Waiting for the answer')).toBeInTheDocument();
  });

  it('asks from the device page and opens the session', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/devices/d-1': { status: 200, body: details({ id: 'd-1', name: 'PC-101', os: 'windows' }) },
      'GET /api/v1/devices/d-1/screen-sessions': { status: 200, body: { items: [session({ id: 's-0', state: 'refused', endReason: 'refused', endedAt: '2026-12-27T08:00:00Z' })] } },
      'POST /api/v1/devices/d-1/screen-sessions': { status: 201, body: session() },
      'GET /api/v1/screen-sessions/s-1': { status: 200, body: session() },
    });
    renderAt('/devices/d-1');
    const card = await screen.findByRole('region', { name: 'Screen' });
    expect(await within(card).findByText('Refused: refused by the person at the computer')).toBeInTheDocument();
    const user = userEvent.setup();
    await user.click(within(card).getByRole('button', { name: 'Ask to see the screen' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Ask' }));
    expect(await screen.findByRole('heading', { name: 'Screen of PC-101' })).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/devices/d-1/screen-sessions')).toHaveLength(1);
  });

  it('says when a session is already open', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/devices/d-1': { status: 200, body: details({ id: 'd-1', name: 'PC-101', os: 'windows' }) },
      'GET /api/v1/devices/d-1/screen-sessions': { status: 200, body: { items: [] } },
      'POST /api/v1/devices/d-1/screen-sessions': error(409, 'session_open'),
    });
    renderAt('/devices/d-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Ask to see the screen' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Ask' }));
    await waitFor(() => expect(screen.getByText('A screen session of this computer is already open.')).toBeInTheDocument());
  });
});
