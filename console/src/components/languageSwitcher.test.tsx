import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { LanguageSwitcher } from './LanguageSwitcher';
import { setLanguageForTest } from '../i18n';

describe('language switcher (map 20.16)', () => {
  afterEach(() => setLanguageForTest('en'));

  it('offers Uzbek, Russian and English and reports the choice', async () => {
    const onChoose = vi.fn();
    render(<LanguageSwitcher onChoose={onChoose} />);
    const select = screen.getByRole('combobox', { name: 'Language' });
    expect([...(select as HTMLSelectElement).options].map((o) => o.text)).toEqual(["O'zbekcha", 'Русский', 'English']);
    await userEvent.setup().selectOptions(select, 'ru');
    expect(onChoose).toHaveBeenCalledWith('ru');
  });

  it('draws the console in the chosen language', () => {
    setLanguageForTest('uz');
    render(<LanguageSwitcher onChoose={() => {}} />);
    expect(screen.getByRole('combobox', { name: 'Til' })).toHaveValue('uz');
    expect(document.documentElement.lang).toBe('uz');
  });
});
