import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { Compliance, RuleLevels } from '../api/types';
import { renderAt } from '../test/render';
import { error, fakeServer, me, page, READ_ONLY } from '../test/server';

const SETS = { items: [
  { id: 's-1', name: 'Base', mode: 'block', entries: 3, currentVersion: 2, rooms: [] },
  { id: 's-2', name: 'Exams', mode: 'allow_only', entries: 1, currentVersion: 1, rooms: [] },
  { id: 's-3', name: 'Draft', mode: 'block', entries: 0, currentVersion: null, rooms: [] },
] };

function levels(overrides: Partial<RuleLevels> = {}): RuleLevels {
  return {
    organization: { id: 's-1', name: 'Base', version: 2 },
    branches: [
      { level: 'branch', id: 'b-1', name: 'Main', ruleSet: null, priority: null },
      { level: 'branch', id: 'b-2', name: 'North', ruleSet: { id: 's-2', name: 'Exams', version: 1 }, priority: null },
    ],
    groups: [{ level: 'group', id: 'g-1', name: 'Grade 9', ruleSet: { id: 's-2', name: 'Exams', version: 1 }, priority: 40 }],
    devices: [{ level: 'device', id: 'd-1', name: 'Teacher-PC', ruleSet: { id: 's-1', name: 'Base', version: 2 }, priority: null }],
    ...overrides,
  };
}

function serve(extra: Record<string, unknown> = {}, permissions?: string[]) {
  return fakeServer({
    'GET /api/v1/me': { status: 200, body: me(permissions) },
    'GET /api/v1/site-rule-levels': { status: 200, body: levels() },
    'GET /api/v1/site-rules': { status: 200, body: SETS },
    'GET /api/v1/groups': page([
      { id: 'g-1', name: 'Grade 9', deviceCount: 3, policies: [], revision: 1 },
      { id: 'g-2', name: 'Robotics', deviceCount: 2, policies: [], revision: 1 },
    ]),
    ...(extra as Record<string, never>),
  });
}

describe('where website rules apply (map section 7)', () => {
  it('shows the organization, branches, groups by priority and computer exceptions', async () => {
    serve();
    renderAt('/site-rule-levels');
    const org = await screen.findByRole('combobox', { name: 'Rule set of the organization' });
    expect(org).toHaveValue('s-1');
    expect(screen.getByRole('combobox', { name: 'Rule set of branch North' })).toHaveValue('s-2');
    expect(screen.getByRole('combobox', { name: 'Rule set of branch Main' })).toHaveValue('');
    // Only published sets are offered.
    expect(within(org).queryByRole('option', { name: /Draft/ })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Grade 9' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Teacher-PC' })).toHaveAttribute('href', '/devices/d-1');
  });

  it('sets a branch rule set and ends the organization one', async () => {
    const server = serve({
      'PUT /api/v1/branches/b-1/site-rules': { status: 200, body: { level: 'branch', id: 'b-1', name: 'Main', ruleSet: { id: 's-2', name: 'Exams', version: 1 }, priority: null } },
      'PUT /api/v1/site-rule-levels/organization': { status: 204 },
    });
    renderAt('/site-rule-levels');
    const main = await screen.findByRole('form', { name: 'Rule set of branch Main' });
    await userEvent.selectOptions(within(main).getByRole('combobox'), 's-2');
    await userEvent.click(within(main).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(server.callsTo('PUT /api/v1/branches/b-1/site-rules')).toHaveLength(1));
    expect(server.callsTo('PUT /api/v1/branches/b-1/site-rules').at(0)?.body).toEqual({ ruleSetId: 's-2' });

    const org = screen.getByRole('form', { name: 'Rule set of the organization' });
    await userEvent.selectOptions(within(org).getByRole('combobox'), '');
    await userEvent.click(within(org).getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(server.callsTo('PUT /api/v1/site-rule-levels/organization')).toHaveLength(1));
    expect(server.callsTo('PUT /api/v1/site-rule-levels/organization').at(0)?.body).toEqual({ ruleSetId: null });
  });

  it('gives a group a rule set with a priority and explains a priority in use', async () => {
    const server = serve({
      'PUT /api/v1/groups/g-2/site-rules': { status: 409, body: { code: 'priority_taken', message: 'Group Grade 9 has this priority.', field: 'priority', requestId: 'r' } },
    });
    renderAt('/site-rule-levels');
    const form = await screen.findByRole('form', { name: 'Group rule set' });
    await within(form).findByRole('option', { name: 'Robotics' });
    await userEvent.selectOptions(within(form).getByRole('combobox', { name: 'Group' }), 'g-2');
    await userEvent.selectOptions(within(form).getByRole('combobox', { name: 'Rule set' }), 's-1');
    await userEvent.click(within(form).getByRole('button', { name: 'Save group rule set' }));
    expect(await screen.findByText('A group needs a priority from 1 to 100.')).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/groups/g-2/site-rules')).toHaveLength(0);
    await userEvent.type(within(form).getByRole('spinbutton', { name: 'Priority (1–100)' }), '40');
    await userEvent.click(within(form).getByRole('button', { name: 'Save group rule set' }));
    expect(await screen.findByText('Group Grade 9 has this priority. Choose another priority (1–100).')).toBeInTheDocument();
    expect(server.callsTo('PUT /api/v1/groups/g-2/site-rules').at(0)?.body).toEqual({ ruleSetId: 's-1', priority: 40 });
  });

  it('removes a group rule set', async () => {
    const server = serve({ 'PUT /api/v1/groups/g-1/site-rules': { status: 204 } });
    renderAt('/site-rule-levels');
    await userEvent.click(await screen.findByRole('button', { name: 'Remove rule set of group Grade 9' }));
    await waitFor(() => expect(server.callsTo('PUT /api/v1/groups/g-1/site-rules')).toHaveLength(1));
    expect(server.callsTo('PUT /api/v1/groups/g-1/site-rules').at(0)?.body).toEqual({ ruleSetId: null, priority: null });
  });

  it('is read-only for a reader and hides groups from a limited user', async () => {
    serve({ 'GET /api/v1/groups': error(403, 'scope_insufficient') }, READ_ONLY);
    renderAt('/site-rule-levels');
    expect(await screen.findByRole('combobox', { name: 'Rule set of the organization' })).toBeDisabled();
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'Groups' })).not.toBeInTheDocument());
  });
});

describe('rules compliance (map 7.19)', () => {
  const answer: Compliance = {
    serverTime: '2026-12-26T10:00:00Z', total: 4,
    summary: { current: 3, outdated: 1, waiting: 0, unsigned: 0 },
    items: [
      { id: 'd-1', name: 'PC-1', state: 'active', room: { id: 'r-1', name: 'Room 3' }, branch: { id: 'b-1', name: 'Main' },
        online: true, lastSeen: '2026-12-26T09:59:50Z', rules: 'current', appliedAt: '2026-12-26T09:00:00Z',
        source: { level: 'branch', id: 'b-1', name: 'Main', ruleSet: { id: 's-1', name: 'Base', version: 2 }, priority: null } },
      { id: 'd-2', name: 'PC-2', state: 'active', room: null, branch: null, online: false, lastSeen: null,
        rules: 'outdated', appliedAt: '2026-12-25T09:00:00Z',
        source: { level: 'organization', id: null, name: 'organization', ruleSet: { id: 's-1', name: 'Base', version: 2 }, priority: null } },
    ],
  };

  it('counts computers per state and names the level of each', async () => {
    const server = serve({ 'GET /api/v1/site-rule-compliance': { status: 200, body: answer } });
    renderAt('/site-rule-compliance');
    expect(await screen.findByTestId('summary-current')).toHaveTextContent('3');
    expect(screen.getByTestId('summary-outdated')).toHaveTextContent('1');
    expect(screen.getByTestId('compliance-rate')).toHaveTextContent('75% of 4 computer(s)');
    expect(screen.getByText('Branch Main: Base')).toBeInTheDocument();
    expect(screen.getByText('Whole organization: Base')).toBeInTheDocument();
    expect(screen.getByTestId('rules-d-2')).toHaveTextContent('Older rules');
    await userEvent.selectOptions(screen.getByRole('combobox', { name: 'Branch' }), 'b-2');
    await waitFor(() => expect(server.callsTo('GET /api/v1/site-rule-compliance').at(-1)?.query.get('branchId')).toBe('b-2'));
  });
});
