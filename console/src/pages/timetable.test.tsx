import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Timetable } from '../api/types';
import { renderAt } from '../test/render';
import { device, error, fakeServer, IT_ADMIN, me, page, READ_ONLY } from '../test/server';

const LESSONS = { id: 's-1', name: 'Lessons only' };
const BREAKS = { id: 's-2', name: 'No games' };

function timetable(overrides: Partial<Timetable> = {}): Timetable {
  return {
    roomId: 'r-1', roomName: 'Room 3', timeZone: 'Asia/Tashkent', outsideLessons: BREAKS,
    lessons: [{ id: 'l-1', weekday: 1, start: '08:30', end: '09:15', ruleSet: LESSONS }],
    revision: 1, now: { ruleSet: LESSONS, lesson: 'l-1', until: '09:15' }, ...overrides,
  };
}

const sets = { status: 200, body: { items: [
  { id: 's-1', name: 'Lessons only', mode: 'allow_only', entries: 3, currentVersion: 1, rooms: [] },
  { id: 's-2', name: 'No games', mode: 'block', entries: 1, currentVersion: 2, rooms: [{ id: 'r-1', name: 'Room 3' }] },
  { id: 's-3', name: 'Draft only', mode: 'block', entries: 0, currentVersion: null, rooms: [] },
] } };

function roomServer(extra: Parameters<typeof fakeServer>[0] = {}, permissions = IT_ADMIN) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/rooms/r-1': { status: 200, body: { id: 'r-1', branchId: 'b-1', name: 'Room 3', deviceCount: 1, revision: 1 } },
    'GET /api/v1/branches': { status: 200, body: { items: [] } },
    'GET /api/v1/devices': page([device()]),
    'GET /api/v1/site-rules': sets,
    'GET /api/v1/rooms/r-1/enrollment-codes': { status: 200, body: { items: [], serverTime: '2026-12-26T10:00:00Z' } },
    ...extra,
  });
}

describe('lesson timetable of a room', () => {
  it('shows what applies now, outside lessons and each lesson', async () => {
    roomServer({ 'GET /api/v1/rooms/r-1/timetable': { status: 200, body: timetable() } });
    renderAt('/rooms/r-1');
    expect(await screen.findByTestId('timetable-now')).toHaveTextContent('Now: Lessons only (lesson) until 09:15');
    expect(screen.getByTestId('room-site-rules')).toHaveTextContent('Website rules outside lessons: No games · Time zone Asia/Tashkent');
    const row = screen.getByRole('cell', { name: '08:30–09:15' }).closest('tr')!;
    expect(within(row).getByText('Monday')).toBeInTheDocument();
    expect(row).toHaveAttribute('aria-current', 'true');
  });

  it('adds lessons, copies Monday to the weekdays and saves with the revision', async () => {
    const server = roomServer({
      'GET /api/v1/rooms/r-1/timetable': { status: 200, body: timetable() },
      'PUT /api/v1/rooms/r-1/timetable': () => ({ status: 200, body: timetable({ revision: 2, lessons: [], now: { ruleSet: BREAKS, lesson: null, until: null } }) }),
    });
    renderAt('/rooms/r-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Edit timetable…' }));
    await user.click(await screen.findByRole('button', { name: 'Add lesson' }));
    // The new lesson follows the last one: same day, 5 minutes later, 45 minutes long.
    expect(screen.getByLabelText('Start of lesson 2')).toHaveValue('09:20');
    expect(screen.getByLabelText('End of lesson 2')).toHaveValue('10:05');
    expect(within(screen.getByLabelText('Rule set of lesson 1')).queryByText('Draft only')).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Copy Monday to Tuesday–Friday' }));
    expect(within(screen.getByRole('dialog')).getAllByRole('row')).toHaveLength(1 + 10);
    await user.click(screen.getByRole('button', { name: 'Save timetable' }));
    expect(await screen.findByText('Timetable saved.')).toBeInTheDocument();
    const body = server.callsTo('PUT /api/v1/rooms/r-1/timetable')[0]?.body as { lessons: { weekday: number; start: string }[]; revision: number };
    expect(body.revision).toBe(1);
    expect(body.lessons).toHaveLength(10);
    expect(body.lessons.filter((l) => l.weekday === 5).map((l) => l.start)).toEqual(['08:30', '09:20']);
    // The rows' local keys stay in the browser: each lesson carries only the contract's fields.
    expect(body.lessons.every((l) => Object.keys(l).sort().join() === 'end,ruleSetId,start,weekday')).toBe(true);
    expect(await screen.findByText('No lessons. Add lessons to apply other website rules during them.')).toBeInTheDocument();
  });

  it('names an overlapping lesson and a lesson whose rule set is not published', async () => {
    let answer = error(422, 'invalid_value', 'lessons[2]');
    roomServer({
      'GET /api/v1/rooms/r-1/timetable': { status: 200, body: timetable() },
      'PUT /api/v1/rooms/r-1/timetable': () => answer,
    });
    renderAt('/rooms/r-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Edit timetable…' }));
    await user.click(await screen.findByRole('button', { name: 'Add lesson' }));
    await user.clear(screen.getByLabelText('Start of lesson 2'));
    await user.type(screen.getByLabelText('Start of lesson 2'), '09:00');
    await user.click(screen.getByRole('button', { name: 'Save timetable' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Lesson 2 (Monday 09:00–10:05) overlaps another lesson on the same day.');
    answer = error(409, 'state_conflict', 'lessons[1].ruleSetId');
    await user.click(screen.getByRole('button', { name: 'Save timetable' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Lesson 1 (Monday 08:30–09:15): publish a version of its rule set first.');
  });

  it('shows the timetable without change controls to a Read-only Operator', async () => {
    roomServer({ 'GET /api/v1/rooms/r-1/timetable': { status: 200, body: timetable({ lessons: [], outsideLessons: null, now: { ruleSet: null, lesson: null, until: null } }) } }, READ_ONLY);
    renderAt('/rooms/r-1');
    expect(await screen.findByTestId('timetable-now')).toHaveTextContent('Now: no website rules (outside lessons)');
    expect(screen.queryByRole('button', { name: 'Edit timetable…' })).not.toBeInTheDocument();
  });
});
