import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { fakeServer } from '../test/server';
import { NoticeBell } from './NoticeBell';

const UNUSUAL = {
  id: 'n-1',
  kind: 'unusual_sign_in',
  details: { network: '198.51.100.0/24', browser: 'Firefox on Linux', email: 'aziza@example.org' },
  createdAt: '2026-12-26T08:00:00Z',
  readAt: null,
};

describe('security notices (D-182)', () => {
  it('shows the unread count, the notices, and marks them read', async () => {
    let read = false;
    const s = fakeServer({
      'GET /api/v1/me/notices': () => ({
        status: 200,
        body: { items: [{ ...UNUSUAL, readAt: read ? '2026-12-26T09:00:00Z' : null }], unread: read ? 0 : 1 },
      }),
      'POST /api/v1/me/notices/read': () => {
        read = true;
        return { status: 200, body: { marked: 1 } };
      },
    });
    render(<NoticeBell />);
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Security notices, 1 unread' }));
    expect(screen.getByText(/Unusual sign-in of aziza@example.org/)).toHaveTextContent('198.51.100.0/24');
    await user.click(screen.getByRole('button', { name: 'Mark all read' }));
    expect(await screen.findByRole('button', { name: 'Security notices' })).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/me/notices/read')[0]?.body).toEqual({});
  });
});
