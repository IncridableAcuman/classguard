import type { OrganizationKind } from './api/types';
import { L, t } from './i18n';

/** D-288: the kinds of organization, in the order the console offers them. */
export const ORGANIZATION_KINDS: { code: OrganizationKind; label: string }[] = [
  { code: 'school', label: L('School') },
  { code: 'college', label: L('College or university') },
  { code: 'company', label: L('Company') },
  { code: 'government', label: L('Government office') },
  { code: 'other', label: L('Other organization') },
];

/** The translated name of a kind; the code itself for an unknown one. */
export const kindName = (code: string) => t(ORGANIZATION_KINDS.find((k) => k.code === code)?.label ?? code);

/** The kinds as options of a select. */
export const kindOptions = () => ORGANIZATION_KINDS.map((k) => ({ value: k.code, label: t(k.label) }));
