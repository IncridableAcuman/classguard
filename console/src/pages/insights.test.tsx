import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Answer, Cause, DeviceHealth } from '../api/insights';
import { renderAt } from '../test/render';
import { fakeServer, me } from '../test/server';

const memory: Cause = {
  kind: 'memory_pressure', severity: 'warning', devices: 2, of: 3, examples: ['PC-1', 'PC-2'], deviceIds: ['d-1', 'd-2'],
  fixes: ['restart'], advice: ['add_ram'],
};

const poor: DeviceHealth = {
  id: 'd-3', name: 'PC-3', roomId: 'r-1', roomName: '203', score: 40, level: 'poor',
  findings: [{ kind: 'disk_full_soon', severity: 'warning', weight: 10, values: { days: 12, freeGb: 20, growthGbPerDay: 1.5 }, fixes: ['disk_space'], advice: ['free_disk'] }],
};

const answer: Answer = {
  intent: 'causes', scope: 'room', id: 'r-1', name: '203', devices: null, capacity: null,
  causes: { scope: 'room', id: 'r-1', name: '203', devices: 3, causes: [memory], checked: ['processor', 'memory'], notCollected: ['updates', 'error_logs'] },
};

function server(extra: Record<string, unknown> = {}) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me() },
    'GET /api/v1/insights': { status: 200, body: { devices: [poor], causes: [memory] } },
    'GET /api/v1/insights/capacity': { status: 200, body: { rooms: [{ roomId: 'r-1', roomName: '203', devices: 3, measured: 3, cpu30: 41.5, memory30: 88, memoryPressureShare: 67, diskShortShare: 0, cpuLimitInDays: 90, seats: 5, missingComputers: 2, needs: ['memory', 'growing', 'computers'] }] } },
    'POST /api/v1/insights/ask': { status: 200, body: answer },
    'POST /api/v1/insights/fixes': { status: 200, body: { fix: 'restart', created: 2, skipped: 0 } },
    ...extra,
  } as never);
}

describe('AI insights', () => {
  it('answers the question about a slow room and runs a fix only after confirmation', async () => {
    const s = server();
    renderAt('/insights');
    const assistant = await screen.findByRole('region', { name: 'Assistant' });
    const user = userEvent.setup();
    await user.type(within(assistant).getByRole('textbox', { name: 'Your question' }), 'Nima sababdan 203-xonadagi kompyuterlar sekin ishlayapti?');
    await user.click(within(assistant).getByRole('button', { name: 'Ask' }));
    expect(await within(assistant).findByRole('heading', { name: 'Likely causes in room 203 (3 computers)' })).toBeInTheDocument();
    expect(within(assistant).getByText('Not enough memory')).toBeInTheDocument();
    expect(within(assistant).getByText('Add memory (RAM)')).toBeInTheDocument();
    expect(within(assistant).getByText(/Not collected yet: recent updates, error logs\./)).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/insights/ask')[0]?.body).toEqual({ question: 'Nima sababdan 203-xonadagi kompyuterlar sekin ishlayapti?' });

    await user.click(within(assistant).getByRole('button', { name: 'Restart the computers' }));
    const dialog = screen.getByRole('dialog');
    expect(within(dialog).getByText('This creates a task for 2 computers. It is written to the audit log.')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/insights/fixes')).toHaveLength(0);
    await user.click(within(dialog).getByRole('button', { name: 'Confirm' }));
    expect(await screen.findByText('Tasks created: 2; skipped: 0.')).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/insights/fixes')[0]?.body).toEqual({ fix: 'restart', deviceIds: ['d-1', 'd-2'] });
  });

  it('shows each computer with its findings and what each room needs', async () => {
    server();
    renderAt('/insights');
    const health = await screen.findByRole('region', { name: 'Computer health' });
    expect(await within(health).findByText('Poor: 40 of 100')).toBeInTheDocument();
    expect(within(health).getByText('The disk will be full in about 12 days (20 GB free, 1.5 GB more each day)')).toBeInTheDocument();
    const rooms = screen.getByRole('region', { name: 'Room resources' });
    expect(await within(rooms).findByText('more memory; load is growing: the processor limit in about 90 days; 2 more computers: 5 seats, 3 computers')).toBeInTheDocument();
    expect(within(rooms).getByText('3 of 5 seats')).toBeInTheDocument();
  });

  it('says when it cannot tell what a question asks', async () => {
    server({ 'POST /api/v1/insights/ask': { status: 200, body: { ...answer, intent: 'unknown', causes: null } } });
    renderAt('/insights');
    const assistant = await screen.findByRole('region', { name: 'Assistant' });
    await userEvent.setup().click(within(assistant).getByRole('button', { name: 'Is there unusual activity?' }));
    expect(await within(assistant).findByText(/I could not tell what the question asks/)).toBeInTheDocument();
  });

  it('names the room network, a program on many computers and an update, with nothing left uncollected (D-281)', async () => {
    const program: Cause = {
      kind: 'room_heavy_program', severity: 'warning', devices: 3, of: 3, examples: ['PC-1', 'PC-2', 'PC-3'],
      deviceIds: ['d-1', 'd-2', 'd-3'], fixes: ['restart'], advice: ['close_program'], values: { program: 'game.exe' },
    };
    const network: Cause = {
      kind: 'room_network_local', severity: 'critical', devices: 2, of: 3, examples: ['PC-1', 'PC-2'],
      deviceIds: ['d-1', 'd-2'], fixes: ['diagnose'], advice: ['check_switch'], values: {},
    };
    const slow: DeviceHealth = {
      id: 'd-1', name: 'PC-1', roomId: 'r-1', roomName: '203', score: 60, level: 'fair',
      findings: [
        { kind: 'network_local', severity: 'warning', weight: 15, values: { gatewayLoss: 100, serverMs: 40, serverLoss: 0 }, fixes: ['diagnose'], advice: ['check_cable'] },
        { kind: 'recent_update', severity: 'info', weight: 5, values: { update: 'KB5048667', days: 1.2, count: 1 }, fixes: [], advice: ['check_update'] },
      ],
    };
    server({
      'GET /api/v1/insights': { status: 200, body: { devices: [slow], causes: [network, program] } },
      'POST /api/v1/insights/ask': { status: 200, body: { ...answer, causes: { ...answer.causes!, causes: [network, program], notCollected: [] } } },
    });
    renderAt('/insights');
    const health = await screen.findByRole('region', { name: 'Computer health' });
    expect(await within(health).findByText('The local network loses data: 100% of the checks to the router were lost')).toBeInTheDocument();
    expect(within(health).getByText('Update KB5048667 was installed 1.2 days ago; the problems may have started with it')).toBeInTheDocument();
    const assistant = screen.getByRole('region', { name: 'Assistant' });
    const user = userEvent.setup();
    await user.type(within(assistant).getByRole('textbox', { name: 'Your question' }), 'Why is room 203 slow?');
    await user.click(within(assistant).getByRole('button', { name: 'Ask' }));
    expect(await within(assistant).findByText('One program loads many computers: game.exe')).toBeInTheDocument();
    expect(within(assistant).getByText("The room's network equipment (switch or cable) loses data")).toBeInTheDocument();
    expect(within(assistant).getByText('Check the network switch and the router of the room')).toBeInTheDocument();
    expect(within(assistant).queryByText(/Not collected yet/)).not.toBeInTheDocument();
  });
});
