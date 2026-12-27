import { Languages } from 'lucide-react';
import { chooseLanguage, language, LANGUAGES, t, type Language } from '../i18n';
import { cn } from '../lib/utils';

/** Language of the console (map 20.16). The page reloads in the chosen language. */
export function LanguageSwitcher({ className, onChoose = chooseLanguage }: {
  className?: string;
  onChoose?: (next: Language) => void;
}) {
  return (
    <label className={cn('inline-flex items-center gap-1.5 text-sm text-muted-foreground', className)}>
      <Languages className="size-4 shrink-0" aria-hidden="true" />
      <span className="sr-only">{t('Language')}</span>
      <select
        className="h-8 cursor-pointer rounded-md border border-transparent bg-transparent px-1 text-sm text-foreground outline-none hover:border-input focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/30"
        value={language()}
        onChange={(event) => onChoose(event.target.value as Language)}
      >
        {LANGUAGES.map((l) => (
          <option key={l.code} value={l.code} lang={l.code}>
            {l.name}
          </option>
        ))}
      </select>
    </label>
  );
}
