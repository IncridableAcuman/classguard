import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { error, fakeServer, me, READ_ONLY } from '../test/server';

const ZONE = { status: 200, body: { timeZone: 'Asia/Tashkent', revision: 0 } };
const LIST = { status: 200, body: { items: [] } };
const OFF = { dnsFilter: false, revision: 0, changedAt: null, changedByName: null };

function days(counts: number[]) {
  return counts.map((count, i) => ({ day: `2026-12-${String(21 + i).padStart(2, '0')}`, count }));
}

describe('DNS filter and blocked sites (map 8.13 to 8.15)', () => {
  it('turns the DNS filter on with the revision read', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/timetable-settings': ZONE,
      'GET /api/v1/site-rules': LIST,
      'GET /api/v1/web-filter-settings': { status: 200, body: OFF },
      'PUT /api/v1/web-filter-settings': { status: 200, body: { dnsFilter: true, revision: 1, changedAt: '2026-12-27T10:00:00Z', changedByName: 'Aziza Admin' } },
    });
    renderAt('/site-rules');
    const card = await screen.findByLabelText('DNS filter');
    const box = within(card).getByRole('checkbox', { name: 'Also block at DNS level' });
    expect(box).not.toBeChecked();
    await userEvent.click(box);
    expect(await within(card).findByText(/Aziza Admin/)).toBeInTheDocument();
    expect(box).toBeChecked();
    expect(server.callsTo('PUT /api/v1/web-filter-settings').at(0)?.body).toEqual({ dnsFilter: true, revision: 0 });
  });

  it('says why a limited administrator cannot change it', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/timetable-settings': ZONE,
      'GET /api/v1/site-rules': LIST,
      'PUT /api/v1/web-filter-settings': error(403, 'forbidden'),
    });
    renderAt('/site-rules');
    const card = await screen.findByLabelText('DNS filter');
    await userEvent.click(within(card).getByRole('checkbox'));
    expect(await within(card).findByText('Only an administrator of the whole organization can change the DNS filter.')).toBeInTheDocument();
  });

  it('shows the switch read-only to a reader', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(READ_ONLY, 'auditor') },
      'GET /api/v1/timetable-settings': ZONE,
      'GET /api/v1/site-rules': LIST,
    });
    renderAt('/site-rules');
    const card = await screen.findByLabelText('DNS filter');
    expect(within(card).getByRole('checkbox')).toBeDisabled();
  });

  it('shows counts per day, rule set and room, and asks for another period', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/timetable-settings': ZONE,
      'GET /api/v1/site-rules': LIST,
      'GET /api/v1/web-blocks': {
        status: 200,
        body: {
          days: 7, dnsFilter: true, total: 17, devices: 3, byDay: days([0, 0, 0, 0, 2, 5, 10]),
          byRuleSet: [{ id: 's-1', name: 'Social networks', count: 11 }, { id: 's-2', name: 'Games', count: 6 }],
          byRoom: [{ id: 'r-1', name: 'Room 5', branchId: 'b-1', count: 10 }, { id: null, name: null, branchId: null, count: 7 }],
        },
      },
    });
    renderAt('/site-rules');
    const card = await screen.findByLabelText('Blocked sites');
    expect(await within(card).findByText('17 blocked on 3 computers')).toBeInTheDocument();
    expect(within(within(card).getByLabelText('Blocked per day')).getAllByRole('listitem')).toHaveLength(7);
    const sets = within(card).getByRole('list', { name: 'By rule set' });
    expect(within(sets).getAllByRole('listitem').map((li) => li.textContent)).toEqual(['Social networks11', 'Games6']);
    expect(within(within(card).getByRole('list', { name: 'By room' })).getByText('No room')).toBeInTheDocument();

    await userEvent.selectOptions(within(card).getByRole('combobox'), '30');
    await screen.findByLabelText('Blocked sites');
    expect(server.callsTo('GET /api/v1/web-blocks').at(-1)?.query.get('days')).toBe('30');
  });

  it('asks to turn the filter on while nothing is counted', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/timetable-settings': ZONE,
      'GET /api/v1/site-rules': LIST,
    });
    renderAt('/site-rules');
    const card = await screen.findByLabelText('Blocked sites');
    expect(await within(card).findByText('Turn the DNS filter on to count blocked sites.')).toBeInTheDocument();
  });
});
