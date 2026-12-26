import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { Inquiry } from '../api/inquiries';
import { renderAt } from '../test/render';
import { fakeServer, me } from '../test/server';

const OPERATOR = { ...me(['org.manage', 'service.view', 'release.manage'], 'platform_operator'), organization: null };

function inquiry(overrides: Partial<Inquiry> = {}): Inquiry {
  return {
    id: '11111111-1111-4111-8111-111111111111', createdAt: '2026-12-26T09:30:00Z', name: 'Aziza Karimova',
    organization: 'School 12', phone: '+998 50 702 21 71', computers: 30, message: 'Two rooms,\nthirty computers.',
    language: 'uz', state: 'new', changedAt: null, changedByName: null, revision: 1, ...overrides,
  };
}

describe('inquiries page', () => {
  it('lists the inquiries of the landing page in the Platform menu', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/inquiries': { status: 200, body: { items: [inquiry()], nextCursor: null, open: 1 } },
    });
    renderAt('/inquiries');
    const table = await screen.findByTestId('inquiries');
    const row = within(table).getByText('Aziza Karimova').closest('tr')!;
    expect(row).toHaveTextContent('School 12');
    expect(row).toHaveTextContent('30 computers');
    expect(row).toHaveTextContent('Uzbek');
    expect(within(row).getByRole('link', { name: '+998 50 702 21 71' })).toHaveAttribute('href', 'tel:+998507022171');
    expect(screen.getByText(/1 new\./)).toBeInTheDocument();
    const nav = screen.getByRole('navigation', { name: 'Main' });
    expect(within(nav).getByRole('link', { name: /Inquiries/ })).toHaveAttribute('href', '/inquiries');
  });

  it('moves an inquiry to another state with the revision it read', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/inquiries': { status: 200, body: { items: [inquiry()], nextCursor: null, open: 1 } },
      'PATCH /api/v1/inquiries/11111111-1111-4111-8111-111111111111': {
        status: 200, body: inquiry({ state: 'contacted', revision: 2, changedByName: 'First Operator' }),
      },
    });
    renderAt('/inquiries');
    const select = await screen.findByRole('combobox', { name: 'State of the inquiry of Aziza Karimova' });
    fireEvent.change(select, { target: { value: 'contacted' } });
    await waitFor(() => expect(server.callsTo('PATCH /api/v1/inquiries/11111111-1111-4111-8111-111111111111'))
      .toHaveLength(1));
    expect(server.callsTo('PATCH /api/v1/inquiries/11111111-1111-4111-8111-111111111111')[0]?.body)
      .toEqual({ state: 'contacted', revision: 1 });
  });

  it('filters by state', async () => {
    const server = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/inquiries': { status: 200, body: { items: [], nextCursor: null, open: 0 } },
    });
    renderAt('/inquiries');
    expect(await screen.findByText('No inquiries')).toBeInTheDocument();
    fireEvent.change(screen.getByRole('combobox', { name: 'Show inquiries' }), { target: { value: 'closed' } });
    await waitFor(() => expect(server.callsTo('GET /api/v1/inquiries').some((c) => c.query.get('state') === 'closed'))
      .toBe(true));
  });
});
