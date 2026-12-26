import { screen } from '@testing-library/react';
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
    expect(await screen.findByText('This computer is in no room, so it gets no website rules.')).toBeInTheDocument();
    expect(screen.getByTestId('rules-signature')).toHaveTextContent('Not signed: this server has no signing key yet');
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
