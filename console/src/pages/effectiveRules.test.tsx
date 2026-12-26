import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { EffectiveRules } from '../api/types';
import { renderAt } from '../test/render';
import { details, fakeServer, me, page } from '../test/server';

const CHECKSUM = 'ab12cd34ef56'.padEnd(64, '0');

function rules(overrides: Partial<EffectiveRules> = {}): EffectiveRules {
  return {
    checksum: CHECKSUM, keyId: '0123456789abcdef', signed: true,
    content: {
      room: { id: 'r-1', name: 'Room 3' }, timeZone: 'Asia/Tashkent', outsideLessons: 's-2/3',
      lessons: [{ weekday: 1, start: '08:30', end: '09:15', ruleSet: 's-1/1' }],
      ruleSets: {
        's-1/1': { name: 'Lessons only', mode: 'allow_only', domains: ['kundalik.com', 'edu.uz'], pages: [] },
        's-2/3': { name: 'No games', mode: 'block', domains: ['games.example'], pages: ['youtube.com/shorts'] },
      },
    },
    ...overrides,
  };
}

function serve(body: EffectiveRules, permissions?: string[]) {
  fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/devices/d-1': { status: 200, body: details() },
    'GET /api/v1/devices/d-1/events': page([]),
    'GET /api/v1/audit-events': page([]),
    'GET /api/v1/groups': page([]),
    'GET /api/v1/devices/d-1/effective-rules': { status: 200, body },
    'GET /api/v1/site-rules': { status: 200, body: { items: [
      { id: 's-9', name: 'Teacher open', mode: 'block', entries: 1, currentVersion: 2, rooms: [] },
      { id: 's-8', name: 'Draft only', mode: 'block', entries: 0, currentVersion: null, rooms: [] },
    ] } },
  });
}

describe('website rules on a computer', () => {
  it('shows the room, the rules outside lessons, each lesson and the signature', async () => {
    serve(rules());
    renderAt('/devices/d-1');
    expect(await screen.findByText('No games (version 3, block listed sites, 1 domain(s), 1 page(s))')).toBeInTheDocument();
    expect(screen.getByText('Monday 08:30–09:15: Lessons only (version 1, allow only listed sites, 2 domain(s), 0 page(s))')).toBeInTheDocument();
    expect(screen.getByTestId('rules-signature')).toHaveTextContent('Signed with key 0123456789abcdef · checksum ab12cd34ef56');
    expect(screen.getByTestId('rules-room')).toHaveTextContent('Room 3');
  });

  it('says whether the computer applies these rules (C-6)', async () => {
    serve(rules({ applied: { checksum: CHECKSUM, at: '2026-12-28T03:30:00Z', current: true } }));
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('rules-applied')).toHaveTextContent('On the computer: applied since');
  });

  it('says when the computer still applies older rules or none yet', async () => {
    serve(rules({ applied: { checksum: 'ff00ff00ff00'.padEnd(64, '1'), at: '2026-12-28T03:30:00Z', current: false } }));
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('rules-applied')).toHaveTextContent('older rules (checksum ff00ff00ff00)');
  });

  it('says when nothing is applied yet', async () => {
    serve(rules({ applied: null }));
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('rules-applied')).toHaveTextContent('not applied yet');
  });

  it('says when the computer is in no room and when the server cannot sign', async () => {
    serve(rules({ signed: false, keyId: null, content: { room: null, timeZone: 'Asia/Tashkent', outsideLessons: null, lessons: [], ruleSets: {} } }));
    renderAt('/devices/d-1');
    expect(await screen.findByText('This computer is in no room and no other level gives it rules.')).toBeInTheDocument();
    expect(screen.getByTestId('rules-signature')).toHaveTextContent('Not signed: this server has no signing key yet');
  });

  it('names the level the rules come from and explains why it wins (map 7.10 to 7.12)', async () => {
    serve(rules({
      content: { ...rules().content, source: { level: 'group', id: 'g-1', name: 'Grade 9' } },
      resolution: [
        { level: 'group', id: 'g-1', name: 'Grade 9', ruleSet: { id: 's-2', name: 'No games', version: 3 }, priority: 50, wins: true, reason: 'nearest' },
        { level: 'group', id: 'g-2', name: 'Robotics', ruleSet: { id: 's-3', name: 'Robots', version: 1 }, priority: 10, wins: false, reason: 'lower_priority' },
        { level: 'organization', id: null, name: 'organization', ruleSet: { id: 's-4', name: 'Base', version: 1 }, priority: null, wins: false, reason: 'overridden_by_group' },
      ],
    }));
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('rules-source')).toHaveTextContent('Group Grade 9');
    const why = screen.getByTestId('rules-resolution');
    expect(why).toHaveTextContent('Group Grade 9 (priority 50): No games (version 3) — applies');
    expect(why).toHaveTextContent('Group Robotics (priority 10): Robots (version 1) — lower group priority');
    expect(why).toHaveTextContent('Whole organization: Base (version 1) — overridden by group');
  });

  it('sets an exception for this computer with a published rule set (map 7.9)', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/devices/d-1': { status: 200, body: details() },
      'GET /api/v1/devices/d-1/events': page([]),
      'GET /api/v1/audit-events': page([]),
      'GET /api/v1/groups': page([]),
      'GET /api/v1/devices/d-1/effective-rules': { status: 200, body: rules() },
      'GET /api/v1/site-rules': { status: 200, body: { items: [
        { id: 's-9', name: 'Teacher open', mode: 'block', entries: 1, currentVersion: 2, rooms: [] },
        { id: 's-8', name: 'Draft only', mode: 'block', entries: 0, currentVersion: null, rooms: [] },
      ] } },
      'PUT /api/v1/devices/d-1/site-rules': { status: 200, body: { level: 'device', id: 'd-1', name: 'Lab-PC-01', ruleSet: { id: 's-9', name: 'Teacher open', version: 2 }, priority: null } },
    });
    renderAt('/devices/d-1');
    const select = await screen.findByRole('combobox', { name: 'Exception rule set of this computer' });
    expect(screen.queryByRole('option', { name: /Draft only/ })).not.toBeInTheDocument();
    await userEvent.selectOptions(select, 's-9');
    await userEvent.click(within(screen.getByRole('form', { name: 'Exception rule set of this computer' })).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(server.callsTo('PUT /api/v1/devices/d-1/site-rules')).toHaveLength(1));
    expect(server.callsTo('PUT /api/v1/devices/d-1/site-rules').at(0)?.body).toEqual({ ruleSetId: 's-9' });
  });

  it('offers no exception control to a reader', async () => {
    serve(rules(), ['device.read', 'policy.read']);
    renderAt('/devices/d-1');
    expect(await screen.findByTestId('rules-applied')).toBeInTheDocument();
    expect(screen.queryByRole('combobox', { name: 'Exception rule set of this computer' })).not.toBeInTheDocument();
  });

  it('is not shown without policy.read', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(['device.read']) },
      'GET /api/v1/devices/d-1': { status: 200, body: details() },
      'GET /api/v1/devices/d-1/events': page([]),
    });
    renderAt('/devices/d-1');
    expect(await screen.findByRole('heading', { level: 1 })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Website rules on this computer' })).not.toBeInTheDocument();
  });
});
