import { useState } from 'react';
import { t } from '../i18n';
import { Building2, Check, Copy, DoorOpen, Globe2, KeyRound } from 'lucide-react';
import type { Branch } from '../api/types';
import type { BuiltInRole, Roles, ScopeRequest, UserScope } from '../api/users';
import { ROLE_LABEL } from '../api/users';
import { useToast } from '../components/Toasts';
import { Alert } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Checkbox } from '../components/ui/checkbox';
import { NativeSelect } from '../components/ui/native-select';
import { cn } from '../lib/utils';

export const SCOPE_LIMIT = 12;
const BUILT_IN: BuiltInRole[] = ['owner', 'it_administrator', 'read_only_operator'];

/** A role choice as one value: a built-in role code, or "custom:<id>". */
export type RoleChoice = string;

export function roleChoice(role: string, customRoleId: string | null): RoleChoice {
  return role === 'custom' && customRoleId ? `custom:${customRoleId}` : role;
}

export function roleFromChoice(choice: RoleChoice): { role: BuiltInRole } | { role: 'custom'; customRoleId: string } {
  return choice.startsWith('custom:')
    ? { role: 'custom', customRoleId: choice.slice('custom:'.length) }
    : { role: choice as BuiltInRole };
}

/**
 * The roles the actor may give: grantable entries of GET /api/v1/roles. Without that list (not readable or not
 * there yet) the built-in roles are offered and the server decides.
 */
export function RolePicker({
  roles,
  value,
  onChange,
  id,
  disabled,
}: {
  roles: Roles | null;
  value: RoleChoice;
  onChange: (value: RoleChoice) => void;
  id?: string;
  disabled?: boolean;
}) {
  const builtIn = roles ? roles.builtIn.filter((r) => r.grantable).map((r) => r.role) : BUILT_IN;
  const custom = roles ? roles.custom.filter((r) => r.grantable) : [];
  return (
    <NativeSelect id={id} wrapClassName="w-full" value={value} onChange={(e) => onChange(e.target.value)} disabled={disabled}>
      {!builtIn.includes(value as BuiltInRole) && !custom.some((c) => `custom:${c.id}` === value) && (
        <option value={value}>{t('Choose a role…')}</option>
      )}
      <optgroup label={t('Built-in roles')}>
        {builtIn.map((r) => (
          <option key={r} value={r}>
            {t(ROLE_LABEL[r] ?? r)}
          </option>
        ))}
      </optgroup>
      {custom.length > 0 && (
        <optgroup label={t('Custom roles')}>
          {custom.map((r) => (
            <option key={r.id} value={`custom:${r.id}`}>
              {r.name}
            </option>
          ))}
        </optgroup>
      )}
    </NativeSelect>
  );
}

export interface ScopeDraft {
  organizationWide: boolean;
  branches: Set<string>;
  rooms: Set<string>;
}

export function scopeDraftOf(scope: UserScope | null): ScopeDraft {
  if (!scope) return { organizationWide: true, branches: new Set(), rooms: new Set() };
  return {
    organizationWide: scope.organizationWide,
    branches: new Set(scope.branches.map((b) => b.id)),
    rooms: new Set(scope.rooms.map((r) => r.id)),
  };
}

export function scopeRequestOf(draft: ScopeDraft): ScopeRequest {
  return draft.organizationWide
    ? { organizationWide: true }
    : { organizationWide: false, branches: [...draft.branches], rooms: [...draft.rooms] };
}

/** What is wrong with a scope before it is sent, in the words of the server's rules (D-186). */
export function scopeProblem(draft: ScopeDraft, role: RoleChoice): string | null {
  if (role === 'owner' && !draft.organizationWide) return t('An owner always works in the whole organization.');
  if (draft.organizationWide) return null;
  if (draft.branches.size === 0 && draft.rooms.size === 0) return t('Choose at least one branch or room.');
  if (draft.branches.size > SCOPE_LIMIT) return t('Choose at most {count} branches.', { count: SCOPE_LIMIT });
  if (draft.rooms.size > SCOPE_LIMIT) return t('Choose at most {count} rooms.', { count: SCOPE_LIMIT });
  return null;
}

/**
 * Where a user works: the whole organization, or chosen branches (with all their rooms) and single rooms. The list
 * comes from GET /api/v1/branches, already limited to what the actor reaches.
 */
export function ScopePicker({
  branches,
  draft,
  onChange,
  ownerRole,
  disabled,
}: {
  branches: Branch[];
  draft: ScopeDraft;
  onChange: (draft: ScopeDraft) => void;
  ownerRole?: boolean;
  disabled?: boolean;
}) {
  function toggleRoom(id: string, on: boolean) {
    const next = new Set(draft.rooms);
    if (on) next.add(id);
    else next.delete(id);
    onChange({ ...draft, rooms: next });
  }
  const option = (wide: boolean, title: string, text: string, Icon: typeof Globe2) => (
    <label
      className={cn(
        'flex flex-1 cursor-pointer items-start gap-3 rounded-xl border p-3 text-sm transition-colors',
        draft.organizationWide === wide ? 'border-primary/40 bg-primary/5 ring-1 ring-primary/20' : 'hover:bg-accent/60',
        (disabled || (ownerRole && !wide)) && 'cursor-not-allowed opacity-60',
      )}
    >
      <Checkbox
        type="radio"
        name="scope-kind"
        className="mt-0.5"
        checked={draft.organizationWide === wide}
        disabled={disabled || (ownerRole && !wide)}
        onChange={() => onChange({ ...draft, organizationWide: wide })}
      />
      <span className="flex-1">
        <span className="flex items-center gap-1.5 font-medium">
          <Icon className="size-4 text-muted-foreground" aria-hidden="true" />
          {title}
        </span>
        <span className="mt-0.5 block text-xs text-muted-foreground">{text}</span>
      </span>
    </label>
  );
  return (
    <fieldset className="m-0 border-0 p-0">
      <legend className="mb-2 text-sm font-medium">{t('Where this person works')}</legend>
      <div className="flex flex-col gap-2 sm:flex-row">
        {option(true, t('Whole organization'), t('Every branch, room and computer.'), Globe2)}
        {option(false, t('Chosen branches and rooms'), t('Up to {count} branches and {count} rooms.', { count: SCOPE_LIMIT }), Building2)}
      </div>
      {!draft.organizationWide && (
        <div className="mt-3 max-h-64 overflow-auto rounded-xl border p-2" role="group" aria-label={t('Branches and rooms')}>
          {branches.length === 0 ? (
            <p className="p-2 text-sm text-muted-foreground">{t('No branches yet. Create branches and rooms on the Rooms page.')}</p>
          ) : (
            branches.map((b) => {
              const whole = draft.branches.has(b.id);
              return (
                <div key={b.id} className="py-1">
                  <label className="flex cursor-pointer items-center gap-2.5 rounded-md px-2 py-1.5 text-sm font-medium hover:bg-accent">
                    <Checkbox
                      aria-label={t('Whole branch {name}', { name: b.name })}
                      checked={whole}
                      disabled={disabled}
                      onChange={(e) => {
                        const branchesNext = new Set(draft.branches);
                        const roomsNext = new Set(draft.rooms);
                        if (e.target.checked) {
                          branchesNext.add(b.id);
                          // The whole branch covers its rooms: single rooms of it are not sent as well.
                          b.rooms.forEach((r) => roomsNext.delete(r.id));
                        } else {
                          branchesNext.delete(b.id);
                        }
                        onChange({ ...draft, branches: branchesNext, rooms: roomsNext });
                      }}
                    />
                    <Building2 className="size-4 text-muted-foreground" aria-hidden="true" />
                    {b.name}
                    <span className="ml-auto text-xs font-normal text-muted-foreground">
                      {whole
                        ? t('All rooms')
                        : b.rooms.length === 1
                          ? t('{count} room', { count: 1 })
                          : t('{count} rooms', { count: b.rooms.length })}
                    </span>
                  </label>
                  {!whole && b.rooms.length > 0 && (
                    <div className="ml-6 border-l pl-2">
                      {b.rooms.map((r) => (
                        <label
                          key={r.id}
                          className="flex cursor-pointer items-center gap-2.5 rounded-md px-2 py-1 text-sm hover:bg-accent"
                        >
                          <Checkbox
                            checked={draft.rooms.has(r.id)}
                            disabled={disabled}
                            onChange={(e) => toggleRoom(r.id, e.target.checked)}
                            aria-label={`${r.name} (${b.name})`}
                          />
                          <DoorOpen className="size-3.5 text-muted-foreground" aria-hidden="true" />
                          {r.name}
                        </label>
                      ))}
                    </div>
                  )}
                </div>
              );
            })
          )}
        </div>
      )}
    </fieldset>
  );
}

/**
 * The sign-in details of an account with a one-time password (PO decision 2026-12-26), shown only this once: the
 * server keeps only a fingerprint. The administrator hands them over privately; at the first sign-in the person must
 * choose an own password.
 */
export function OneTimePasswordPanel({ title, signInName, email, password, note }: {
  title: string;
  signInName: string | null;
  email: string;
  password: string;
  note: string;
}) {
  const toast = useToast();
  const [copied, setCopied] = useState(false);
  const lines = [
    ...(signInName ? [t('Organization sign-in name: {name}', { name: signInName })] : []),
    t('E-mail: {email}', { email }),
    t('One-time password: {password}', { password }),
  ];
  async function copy() {
    try {
      await navigator.clipboard.writeText(lines.join('\n'));
      setCopied(true);
      toast('success', t('Copied to the clipboard.'));
    } catch {
      toast('error', t('The browser did not allow copying. Select the details and copy them by hand.'));
    }
  }
  return (
    <div className="rounded-xl border border-warning/40 bg-warning/5 p-4 ring-4 ring-warning/10">
      <p className="mb-2 flex items-center gap-2 text-sm font-semibold">
        <KeyRound className="size-4 text-warning" aria-hidden="true" />
        {title}
      </p>
      <Alert as="p" variant="warning" className="my-2">
        {note} {t('It is shown only this once; ClassGuard keeps only a fingerprint.')}
      </Alert>
      <dl className="my-3 grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
        {signInName && (
          <>
            <dt className="text-muted-foreground">{t('Organization')}</dt>
            <dd className="font-mono">{signInName}</dd>
          </>
        )}
        <dt className="text-muted-foreground">{t('E-mail')}</dt>
        <dd className="font-mono break-all">{email}</dd>
        <dt className="text-muted-foreground">{t('One-time password')}</dt>
        <dd>
          <code className="rounded-md border bg-card px-2 py-0.5 font-mono text-sm select-all" aria-label={t('One-time password for {email}', { email })}>
            {password}
          </code>
        </dd>
      </dl>
      <Button variant="outline" size="sm" onClick={copy}>
        {copied ? <Check aria-hidden="true" /> : <Copy aria-hidden="true" />}
        {copied ? t('Copied') : t('Copy sign-in details')}
      </Button>
    </div>
  );
}
