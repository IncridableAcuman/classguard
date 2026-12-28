import { fireEvent, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it } from 'vitest';
import { renderAt } from '../test/render';
import { fakeServer, me, page } from '../test/server';

describe('folding the console menu', () => {
  afterEach(() => window.localStorage.clear());

  it('folds the menu to icons, names an item on hover, and remembers the choice', async () => {
    fakeServer({ 'GET /api/v1/me': { status: 200, body: me() }, 'GET /api/v1/devices': page([]), 'GET /api/v1/groups': page([]) });
    const view = renderAt('/groups');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: 'Collapse menu' }));
    expect(window.localStorage.getItem('classguard.menu.folded')).toBe('1');
    const groups = screen.getByRole('link', { name: 'Groups' });
    // The name stays for screen readers; sighted users see it in a tooltip beside the icon.
    expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();
    fireEvent.mouseEnter(groups);
    expect(screen.getByRole('tooltip')).toHaveTextContent('Groups');
    fireEvent.mouseLeave(groups);
    view.unmount();

    renderAt('/groups');
    await user.click(await screen.findByRole('button', { name: 'Expand menu' }));
    expect(window.localStorage.getItem('classguard.menu.folded')).toBe('0');
    fireEvent.mouseEnter(screen.getByRole('link', { name: 'Groups' }));
    expect(screen.queryByRole('tooltip')).not.toBeInTheDocument();
  });
});
