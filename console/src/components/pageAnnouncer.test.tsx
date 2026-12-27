import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { setLanguageForTest } from '../i18n';
import { renderAt } from '../test/render';
import { fakeServer, IT_ADMIN, me } from '../test/server';
import { PageTitle, titleFor } from './PageAnnouncer';

function phoneScreen() {
  vi.stubGlobal('matchMedia', (query: string) => ({
    matches: false, media: query, addEventListener: () => {}, removeEventListener: () => {},
  }));
}

describe('page announcements for screen readers (map 20.15)', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    setLanguageForTest('en');
  });

  it('names the browser tab after the top heading, in the chosen language', async () => {
    setLanguageForTest('uz');
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) } });
    render(<PageTitle />);
    renderAt('/devices');
    await waitFor(() => expect(document.title).toBe('Qurilmalar · ClassGuard'));
    expect(titleFor(null)).toBe('ClassGuard');
    expect(titleFor('  Server\n settings ')).toBe('Server settings · ClassGuard');
  });

  it('moves focus to the new page heading after a move from the menu, not on the first page', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) } });
    renderAt('/devices');
    const first = await screen.findByRole('heading', { level: 1, name: 'Devices' });
    expect(first).not.toHaveFocus();
    await userEvent.setup().click(screen.getByRole('link', { name: 'Alerts' }));
    await waitFor(() => expect(screen.getByRole('heading', { level: 1, name: 'Alerts' })).toHaveFocus());
  });

  it('keeps the closed phone menu out of reach and returns focus to the menu button', async () => {
    phoneScreen();
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me(IT_ADMIN) } });
    const { container } = renderAt('/devices');
    await screen.findByRole('heading', { level: 1, name: 'Devices' });
    const menu = container.querySelector('#console-menu')!;
    expect(menu).toHaveAttribute('inert');
    const user = userEvent.setup();
    const open = screen.getByRole('button', { name: 'Open menu' });
    expect(open).toHaveAttribute('aria-controls', 'console-menu');
    await user.click(open);
    await waitFor(() => expect(screen.getByRole('button', { name: 'Close menu' })).toHaveFocus());
    expect(menu).not.toHaveAttribute('inert');
    await user.keyboard('{Escape}');
    expect(open).toHaveFocus();
    expect(menu).toHaveAttribute('inert');
  });
});
