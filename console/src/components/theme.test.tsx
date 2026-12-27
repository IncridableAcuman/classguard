import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { THEME_STORAGE_KEY, ThemeProvider, useTheme } from './Theme';

function Toggle() {
  const { theme, toggle } = useTheme();
  return <button onClick={toggle}>{theme}</button>;
}

function systemDark() {
  vi.stubGlobal('matchMedia', (query: string) => ({ matches: query.includes('dark'), media: query, addEventListener() {}, removeEventListener() {} }));
}

describe('theme', () => {
  afterEach(() => {
    window.localStorage.clear();
    vi.unstubAllGlobals();
  });

  it('keeps the light theme the user picked after a reload, such as a language change', async () => {
    systemDark();
    const first = render(<ThemeProvider><Toggle /></ThemeProvider>);
    expect(screen.getByRole('button')).toHaveTextContent('dark');
    await userEvent.click(screen.getByRole('button'));
    expect(document.documentElement).not.toHaveClass('dark');
    first.unmount(); // the reload of chooseLanguage

    render(<ThemeProvider><Toggle /></ThemeProvider>);
    expect(screen.getByRole('button')).toHaveTextContent('light');
    expect(document.documentElement).not.toHaveClass('dark');
    expect(window.localStorage.getItem(THEME_STORAGE_KEY)).toBe('light');
  });

  it('follows the system and stores nothing until the user picks', () => {
    systemDark();
    render(<ThemeProvider><Toggle /></ThemeProvider>);
    expect(screen.getByRole('button')).toHaveTextContent('dark');
    expect(window.localStorage.length).toBe(0);
  });
});
