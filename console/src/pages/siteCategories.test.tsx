import { screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import type { SiteRules } from '../api/types';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';

const OPERATOR = { ...me(['org.manage', 'service.view', 'release.manage'], 'platform_operator'), organization: null };
const ATTRIBUTION = 'Category lists: UT1 blacklists, Université Toulouse Capitole, CC BY-SA 4.0';

const CATALOG = {
  status: 200,
  body: {
    items: [
      { id: 'adult', name: 'Adult content', domains: 4500000, importedAt: '2026-12-27T08:00:00Z' },
      { id: 'games', name: 'Games', domains: 30000, importedAt: '2026-12-27T08:00:00Z' },
      { id: 'social_networks', name: 'Social networks', domains: null, importedAt: null },
    ],
    attribution: ATTRIBUTION,
  },
};

function rules(overrides: Partial<SiteRules> = {}): SiteRules {
  return {
    id: 's-1',
    name: 'Breaks',
    draft: { mode: 'block', domains: ['games.example'], pages: [], categories: ['games'], published: true, changedAt: '2026-12-26T08:00:00Z', changedBy: 'Aziza Admin' },
    currentVersion: 1,
    versions: [{ version: 1, mode: 'block', domains: ['games.example'], pages: [], categories: ['games'], publishedAt: '2026-12-26T08:00:00Z', publishedBy: { id: 'u-1', name: 'Aziza Admin' } }],
    rooms: [],
    createdAt: '2026-12-26T07:00:00Z',
    archivedAt: null,
    revision: 3,
    ...overrides,
  };
}

describe('site categories (map 8.6, D-263)', () => {
  it('chooses categories in a block rule set and shows where the lists come from', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/site-rules/s-1': { status: 200, body: rules() },
      'GET /api/v1/site-categories': CATALOG,
      'PATCH /api/v1/site-rules/s-1': { status: 200, body: rules({ revision: 4 }) },
    });
    const user = userEvent.setup();
    renderAt('/site-rules/s-1');
    const box = await screen.findByTestId('site-categories');
    expect(within(box).getByRole('checkbox', { name: 'Games' })).toBeChecked();
    expect(within(box).getByText(/list not loaded/)).toBeInTheDocument();
    expect(screen.getByTestId('category-attribution')).toHaveTextContent('CC BY-SA 4.0');
    expect(screen.getByText(/1 site categories/)).toBeInTheDocument();
    await user.click(within(box).getByRole('checkbox', { name: 'Adult content' }));
    await user.click(screen.getByRole('button', { name: 'Save draft' }));
    await screen.findByText('Draft saved.');
    expect(server.callsTo('PATCH /api/v1/site-rules/s-1')[0]?.body).toMatchObject({ categories: ['games', 'adult'], revision: 3 });
  });

  it('explains that an allow-only set cannot be published with categories', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me() },
      'GET /api/v1/site-rules/s-1': { status: 200, body: rules({ draft: { ...rules().draft, mode: 'allow_only', published: false } }) },
      'GET /api/v1/site-categories': CATALOG,
      'POST /api/v1/site-rules/s-1/versions': error(422, 'invalid_value', 'categories'),
    });
    const user = userEvent.setup();
    renderAt('/site-rules/s-1');
    const box = await screen.findByTestId('site-categories');
    expect(within(box).getByRole('checkbox', { name: 'Adult content' })).toBeDisabled();
    expect(within(box).getByText('Categories work only in a “block” rule set.')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Publish draft' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Site categories work only in a “block” rule set');
  });

  it('lets the Platform Operator upload a category file in parts', async () => {
    let loaded = false;
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/site-category-lists': () => ({
        status: 200,
        body: {
          items: [
            { id: 'games', name: 'Games', source: 'games', upload: null, list: loaded
              ? { domains: 3, size: 36, sha256: 'a'.repeat(64), importedAt: '2026-12-27T09:00:00Z', importedByName: 'Olim Operator' }
              : null },
            { id: 'ads', name: 'Advertising', source: 'publicite', list: null, upload: null },
          ],
          partSize: 4, maxSize: 268435456, attribution: ATTRIBUTION,
        },
      }),
      'POST /api/v1/site-category-uploads': { status: 201, body: { id: 'u-1', category: 'games', size: 10, partsExpected: 3, partsStored: 0, createdAt: '2026-12-27T09:00:00Z', createdByName: 'Olim Operator' } },
      'PUT /api/v1/site-category-uploads/u-1/parts/0': { status: 204, body: undefined },
      'PUT /api/v1/site-category-uploads/u-1/parts/1': { status: 204, body: undefined },
      'PUT /api/v1/site-category-uploads/u-1/parts/2': { status: 204, body: undefined },
      'POST /api/v1/site-category-uploads/u-1/completion': () => {
        loaded = true;
        return { status: 200, body: { domains: 3, size: 36, sha256: 'a'.repeat(64), importedAt: '2026-12-27T09:00:00Z', importedByName: 'Olim Operator' } };
      },
    });
    const user = userEvent.setup();
    renderAt('/site-category-lists');
    const row = await screen.findByTestId('category-games');
    expect(within(row).getByText('Not loaded')).toBeInTheDocument();
    expect(screen.getByTestId('category-attribution')).toHaveTextContent('UT1');
    await user.click(within(row).getByRole('button', { name: 'Upload' }));
    const dialog = await screen.findByRole('dialog');
    await user.upload(within(dialog).getByLabelText(/File/), new File(['a.example\n'], 'domains', { type: 'text/plain' }));
    await user.click(within(dialog).getByRole('button', { name: 'Upload' }));
    expect(await screen.findByText('Games: 3 domains loaded.')).toBeInTheDocument();
    expect(server.callsTo('POST /api/v1/site-category-uploads')[0]?.body).toEqual({ category: 'games', size: 10 });
    expect(server.callsTo('PUT /api/v1/site-category-uploads/u-1/parts/0')[0]?.body).toEqual({ data: btoa('a.ex') });
    expect(await within(await screen.findByTestId('category-games')).findByText(/3 domains, loaded by Olim Operator/)).toBeInTheDocument();
  });

  it('says when no domain could be read from the file', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/site-category-lists': { status: 200, body: { items: [{ id: 'games', name: 'Games', source: 'games', list: null, upload: null }], partSize: 1048576, maxSize: 268435456, attribution: ATTRIBUTION } },
      'POST /api/v1/site-category-uploads': { status: 201, body: { id: 'u-1', category: 'games', size: 3, partsExpected: 1, partsStored: 0, createdAt: '2026-12-27T09:00:00Z', createdByName: 'Olim Operator' } },
      'PUT /api/v1/site-category-uploads/u-1/parts/0': { status: 204, body: undefined },
      'POST /api/v1/site-category-uploads/u-1/completion': error(422, 'invalid_value', 'file'),
    });
    const user = userEvent.setup();
    renderAt('/site-category-lists');
    await user.click(within(await screen.findByTestId('category-games')).getByRole('button', { name: 'Upload' }));
    const dialog = await screen.findByRole('dialog');
    await user.upload(within(dialog).getByLabelText(/File/), new File(['xyz'], 'x.txt'));
    await user.click(within(dialog).getByRole('button', { name: 'Upload' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('No domain could be read from this file');
  });
});
