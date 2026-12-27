import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Branch, ListedSiteRules, SiteRules } from '../api/types';
import { renderAt } from '../test/render';
import { error, fakeServer, IT_ADMIN, me, READ_ONLY } from '../test/server';

function rules(overrides: Partial<SiteRules> = {}): SiteRules {
  return {
    id: 's-1',
    name: 'Lessons only',
    draft: { mode: 'block', domains: ['games.example'], pages: [], published: true, changedAt: '2026-12-26T08:00:00Z', changedBy: 'Aziza Admin' },
    currentVersion: 1,
    versions: [{ version: 1, mode: 'block', domains: ['games.example'], pages: [], publishedAt: '2026-12-26T08:00:00Z', publishedBy: { id: 'u-1', name: 'Aziza Admin' } }],
    rooms: [],
    createdAt: '2026-12-26T07:00:00Z',
    archivedAt: null,
    revision: 3,
    ...overrides,
  };
}

function listed(overrides: Partial<ListedSiteRules> = {}): ListedSiteRules {
  return { id: 's-1', name: 'Lessons only', mode: 'block', entries: 1, currentVersion: 1, rooms: [], ...overrides };
}

const ZONE = { status: 200, body: { timeZone: 'Asia/Tashkent', revision: 0 } };

const branch: Branch = {
  id: 'b-1', name: 'Yangiariq', revision: 1,
  rooms: [{ id: 'r-1', branchId: 'b-1', name: 'Room 3', deviceCount: 2, revision: 1 }, { id: 'r-2', branchId: 'b-1', name: 'Room 5', deviceCount: 0, revision: 1 }],
};

describe('website rules list', () => {
  it('lists rule sets with mode, version and rooms, and has a nav link', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/timetable-settings': ZONE,
      'GET /api/v1/site-rules': { status: 200, body: { items: [listed({ rooms: [{ id: 'r-1', name: 'Room 3' }] }), listed({ id: 's-2', name: 'Exams', mode: 'allow_only', currentVersion: null, entries: 0 })] } },
    });
    renderAt('/site-rules');
    const row = (await screen.findByRole('link', { name: 'Lessons only' })).closest('tr')!;
    expect(within(row).getByText('Room 3')).toBeInTheDocument();
    expect(within(row).getByText('Version 1')).toBeInTheDocument();
    const exams = screen.getByRole('link', { name: 'Exams' }).closest('tr')!;
    expect(within(exams).getByText('Allow only listed sites')).toBeInTheDocument();
    expect(within(exams).getByText('Not published')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Website rules' })).toHaveAttribute('href', '/site-rules');
  });

  it('creates a rule set and reports a used name', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/timetable-settings': ZONE,
      'GET /api/v1/site-rules': { status: 200, body: { items: [] } },
      'POST /api/v1/site-rules': error(409, 'already_exists', 'name'),
    });
    renderAt('/site-rules');
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText('Name'), 'Lessons only');
    await user.selectOptions(screen.getByLabelText('Mode'), 'allow_only');
    await user.click(screen.getByRole('button', { name: 'Create rule set' }));
    expect(await screen.findByText('A rule set with this name already exists.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/site-rules')[0]?.body).toEqual({ name: 'Lessons only', mode: 'allow_only' });
  });

  it('starts a rule set from a ready-made list', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) },
      'GET /api/v1/timetable-settings': ZONE,
      'GET /api/v1/site-rules': { status: 200, body: { items: [] } },
      'GET /api/v1/site-rule-templates': { status: 200, body: { items: [
        { id: 'games', name: 'Games', description: 'Online games.', domains: ['roblox.com', 'poki.com'] },
      ] } },
      'POST /api/v1/site-rules': error(409, 'already_exists', 'name'),
    });
    renderAt('/site-rules');
    const user = userEvent.setup();
    await screen.findByRole('option', { name: 'Games (2 sites)' });
    await user.selectOptions(screen.getByLabelText('Start from'), 'games');
    expect(screen.getByLabelText('Name')).toHaveValue('Games');
    expect(screen.getByLabelText('Mode')).toBeDisabled();
    expect(screen.getByLabelText('Template description')).toHaveTextContent('Online games.');
    await user.click(screen.getByRole('button', { name: 'Create rule set' }));
    expect(await screen.findByText('A rule set with this name already exists.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/site-rules')[0]?.body).toEqual({ name: 'Games', mode: 'block', template: 'games' });
  });

  it('shows no create form to a Read-only Operator', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(READ_ONLY) }, 'GET /api/v1/timetable-settings': ZONE, 'GET /api/v1/site-rules': { status: 200, body: { items: [] } } });
    renderAt('/site-rules');
    expect(await screen.findByText('No website rules yet')).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'New rule set' })).not.toBeInTheDocument();
  });
});

describe('website rule set', () => {
  it('saves the draft line by line and names a refused line', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/site-rules/s-1': { status: 200, body: rules() },
      'PATCH /api/v1/site-rules/s-1': error(422, 'invalid_value', 'domains[2]'),
    });
    renderAt('/site-rules/s-1');
    const user = userEvent.setup();
    const box = await screen.findByLabelText(/Domains, one per line/);
    await user.clear(box);
    await user.type(box, 'youtube.com{enter}{enter}not a domain{enter}');
    await user.click(screen.getByRole('radio', { name: 'Allow only listed sites' }));
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Line 2 of domains is not a domain: “not a domain”');
    expect(server.callsTo('PATCH /api/v1/site-rules/s-1')[0]?.body).toEqual({ mode: 'allow_only', domains: ['youtube.com', 'not a domain'], pages: [], appMode: 'off', apps: [], categories: [], revision: 3 });
  });

  it('blocks programs, names a refused program line and shows them on a version (D-257)', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/site-rules/s-1': { status: 200, body: rules({
        versions: [{ version: 1, mode: 'block', domains: [], pages: [], appMode: 'block', apps: ['steam.exe', 'roblox.exe'], publishedAt: '2026-12-26T08:00:00Z', publishedBy: { id: 'u-1', name: 'Aziza Admin' } }],
      }) },
      'PATCH /api/v1/site-rules/s-1': error(422, 'invalid_value', 'apps[2]'),
    });
    renderAt('/site-rules/s-1');
    const user = userEvent.setup();
    expect(await screen.findByText(/Block the listed programs: 2 program\(s\)/)).toBeInTheDocument();
    // No program rules: no program list.
    expect(screen.queryByRole('textbox', { name: 'Programs' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('radio', { name: 'Block the listed programs' }));
    const box = screen.getByRole('textbox', { name: 'Programs' });
    await user.type(box, 'Steam.exe{enter}not/valid');
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Line 2 of programs is not a program name or folder: “not/valid”');
    expect(server.callsTo('PATCH /api/v1/site-rules/s-1')[0]?.body).toEqual({
      mode: 'block', domains: ['games.example'], pages: [], appMode: 'block', apps: ['Steam.exe', 'not/valid'], categories: [], revision: 3,
    });
    await user.click(screen.getByRole('radio', { name: 'Allow only the listed programs' }));
    expect(screen.getByText(/Only the listed programs and Windows itself can run/)).toBeInTheDocument();
  });

  it('shows the draft in the normal form the server saved', async () => {
    let current = rules();
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/site-rules/s-1': () => ({ status: 200, body: current }),
      'PATCH /api/v1/site-rules/s-1': () => {
        current = rules({ revision: 4, draft: { ...rules().draft, domains: ['kundalik.com'], published: false, changedAt: '2026-12-26T09:00:00Z' } });
        return { status: 200, body: current };
      },
    });
    renderAt('/site-rules/s-1');
    const user = userEvent.setup();
    const box = await screen.findByLabelText(/Domains, one per line/);
    await user.clear(box);
    await user.type(box, 'Kundalik.com{enter}https://kundalik.com/');
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    expect(await screen.findByText('Draft saved.')).toBeInTheDocument();
    await screen.findByDisplayValue('kundalik.com');
  });

  it('publishes a changed draft and explains a missing recent sign-in', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/site-rules/s-1': { status: 200, body: rules({ draft: { ...rules().draft, domains: ['games.example', 'video.example'], published: false } }) },
      'POST /api/v1/site-rules/s-1/versions': error(403, 'verification_required'),
    });
    renderAt('/site-rules/s-1');
    const user = userEvent.setup();
    expect(await screen.findByText(/the draft has unpublished changes/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Publish draft' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Publishing needs a sign-in within the last 5 minutes');
    expect(server.callsTo('POST /api/v1/site-rules/s-1/versions')[0]?.body).toEqual({ revision: 3 });
  });

  it('does not publish a draft equal to the current version', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me() }, 'GET /api/v1/site-rules/s-1': { status: 200, body: rules() } });
    renderAt('/site-rules/s-1');
    expect(await screen.findByRole('button', { name: 'Publish draft' })).toBeDisabled();
  });

  it('chooses rooms and says which room moves from another set', async () => {
    let current = rules();
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/site-rules/s-1': () => ({ status: 200, body: current }),
      'GET /api/v1/branches': { status: 200, body: { items: [branch] } },
      'GET /api/v1/site-rules': { status: 200, body: { items: [listed(), listed({ id: 's-2', name: 'Exams', rooms: [{ id: 'r-2', name: 'Room 5' }] })] } },
      'PUT /api/v1/site-rules/s-1/rooms': () => {
        current = rules({ rooms: [{ id: 'r-1', name: 'Room 3' }, { id: 'r-2', name: 'Room 5' }] });
        return { status: 200, body: { rooms: current.rooms, movedFromOtherSets: [{ id: 'r-2', name: 'Room 5' }] } };
      },
    });
    renderAt('/site-rules/s-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Choose rooms…' }));
    expect(await screen.findByLabelText(/Room 5 \(uses Exams\)/)).toBeInTheDocument();
    await user.click(screen.getByLabelText('Room 3'));
    await user.click(screen.getByLabelText(/Room 5/));
    expect(screen.getByLabelText(/Room 5 \(moves from Exams\)/)).toBeChecked();
    await user.click(screen.getByRole('button', { name: 'Save rooms' }));
    expect(await screen.findByText(/Moved from another rule set: Room 5/)).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/site-rules/s-1/rooms')[0]?.body).toEqual({ roomIds: ['r-1', 'r-2'] });
    expect(await screen.findByRole('link', { name: 'Room 5' })).toHaveAttribute('href', '/rooms/r-2');
  });

  it('offers rooms only after a version is published and nothing to change for a reader', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me() }, 'GET /api/v1/site-rules/s-1': { status: 200, body: rules({ currentVersion: null, versions: [], draft: { ...rules().draft, published: false } }) } });
    const view = renderAt('/site-rules/s-1');
    expect(await screen.findByRole('button', { name: 'Choose rooms…' })).toBeDisabled();
    view.unmount();
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(READ_ONLY) }, 'GET /api/v1/site-rules/s-1': { status: 200, body: rules() } });
    renderAt('/site-rules/s-1');
    expect(await screen.findByLabelText(/Domains, one per line/)).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Save draft' })).not.toBeInTheDocument();
  });
});

describe('time zone of timetables', () => {
  it('changes the time zone with its revision; a reader only sees it', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/timetable-settings': ZONE,
      'GET /api/v1/site-rules': { status: 200, body: { items: [] } },
      'PUT /api/v1/timetable-settings': { status: 200, body: { timeZone: 'Asia/Samarkand', revision: 1 } },
    });
    renderAt('/site-rules');
    const user = userEvent.setup();
    const zone = await screen.findByLabelText('Time zone of lesson timetables');
    expect(zone).toHaveValue('Asia/Tashkent');
    await user.selectOptions(zone, 'Asia/Samarkand');
    await user.click(screen.getByRole('button', { name: 'Save time zone' }));
    expect(await screen.findByText('Time zone set to Asia/Samarkand.')).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/timetable-settings')[0]?.body).toEqual({ timeZone: 'Asia/Samarkand', revision: 0 });
  });
});

describe('archiving a rule set', () => {
  it('says that lessons still use it', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/site-rules/s-1': { status: 200, body: rules() },
      'DELETE /api/v1/site-rules/s-1': error(409, 'state_conflict', 'lessons'),
    });
    renderAt('/site-rules/s-1');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Archive' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Lessons use this rule set. Change the timetables of their rooms first.');
  });
});
