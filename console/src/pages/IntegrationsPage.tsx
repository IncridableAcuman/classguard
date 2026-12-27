import { Fragment, useMemo, useState, type FormEvent, type ReactNode } from 'react';
import { ApiError, describeError } from '../api/client';
import { integrations, type ApiToken, type CreatedApiToken, type TokenPermission } from '../api/integrations';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { SiemSection, WebhooksSection } from './IntegrationHooks';
import { dateTime } from '../format';
import { L, t } from '../i18n';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Checkbox } from '../components/ui/checkbox';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

export const PERMISSION_LABELS: Record<TokenPermission, string> = {
  'device.read': L('Computers (read)'),
  'policy.read': L('Policies and website rules (read)'),
  'audit.read': L('Audit log and security events (read)'),
  'data.export': L('Report and audit exports'),
};

/** Same rules as the server (D-227): 1 to 100 characters, no control characters. */
export function tokenNameProblem(value: string): string | null {
  const trimmed = value.trim();
  if (trimmed.length === 0) return t('Enter a name.');
  if (trimmed.length > 100) return t('The name can have at most 100 characters.');
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u001f\u007f-\u009f]/.test(trimmed)) return t('The name cannot contain control characters.');
  return null;
}

/** A whole number of days from 1 to 366. */
export function daysProblem(value: string): string | null {
  if (!/^\d{1,3}$/.test(value.trim())) return t('Enter a whole number of days from 1 to 366.');
  const days = Number(value.trim());
  return days >= 1 && days <= 366 ? null : t('Enter a whole number of days from 1 to 366.');
}

export function tokenState(token: ApiToken, now = Date.now()): 'active' | 'expired' | 'revoked' {
  if (token.revokedAt) return 'revoked';
  return Date.parse(token.expiresAt) <= now ? 'expired' : 'active';
}

/**
 * Puts elements into a translated sentence: each {name} left in the text by t() is replaced by parts[name], so the
 * whole sentence stays one entry and each language keeps its own word order.
 */
function rich(text: string, parts: Record<string, ReactNode>): ReactNode {
  return text.split(/(\{\w+\})/).map((piece, i) => {
    const name = /^\{(\w+)\}$/.exec(piece)?.[1];
    return <Fragment key={i}>{name && name in parts ? parts[name] : piece}</Fragment>;
  });
}

const STATE_TONE = { active: 'success', expired: 'neutral', revoked: 'danger' } as const;
const STATE_LABEL = { active: L('Active'), expired: L('Expired'), revoked: L('Revoked') };

/**
 * Integrations of an organization (map section 19). API tokens let other programs (Power BI, Excel, scripts,
 * monitoring) read through the REST API; the API reference lists every route of this build.
 */
export function IntegrationsPage() {
  return (
    <section aria-labelledby="integrations-title">
      <PageHeader>
        <div>
          <h1 id="integrations-title">{t('Integrations')}</h1>
          <p className="text-muted-foreground">
            {t('Connect other programs to ClassGuard: read data through the REST API with a token.')}
          </p>
        </div>
      </PageHeader>
      <ApiTokensSection />
      <WebhooksSection />
      <SiemSection />
      <ApiReferenceSection />
    </section>
  );
}

function ApiTokensSection() {
  const { me } = useAuth();
  const list = useLoad((signal) => integrations.apiTokens(signal), []);
  const [created, setCreated] = useState<CreatedApiToken | null>(null);
  const [revoking, setRevoking] = useState<ApiToken | null>(null);
  const own = new Set(me?.permissions ?? []);

  return (
    <section aria-labelledby="tokens-title" className="mb-8">
      <h2 id="tokens-title">{t('API tokens')}</h2>
      <p className="text-muted-foreground mb-3 text-sm">
        {rich(t('A token reads only (GET requests), reaches the whole organization with the permissions chosen for it, and ends at its expiry or when it is revoked. Send it as {header}.'), {
          header: <code>Authorization: Bearer cg_…</code>,
        })}
      </p>
      {created ? (
        <Reveal token={created} onDone={() => setCreated(null)} />
      ) : list.data ? (
        <CreateForm offered={list.data.permissions.filter((p) => own.has(p))}
          onCreated={(token) => { setCreated(token); list.reload(); }} />
      ) : null}

      {list.loading && !list.data ? (
        <Loading label={t('Loading API tokens')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : list.data && list.data.items.length === 0 ? (
        <EmptyState title={t('No API tokens yet')}>{t('Tokens you create appear here; their values never do.')}</EmptyState>
      ) : list.data ? (
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Name')}</TableHead>
              <TableHead scope="col">{t('Permissions')}</TableHead>
              <TableHead scope="col">{t('State')}</TableHead>
              <TableHead scope="col">{t('Created')}</TableHead>
              <TableHead scope="col">{t('Last used')}</TableHead>
              <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {list.data.items.map((token) => {
              const state = tokenState(token);
              return (
                <TableRow key={token.id}>
                  <TableCell>
                    {token.name}
                    <div className="text-muted-foreground font-mono text-xs">{token.prefix}…</div>
                  </TableCell>
                  <TableCell className="text-sm">{token.permissions.map((p) => (PERMISSION_LABELS[p] ? t(PERMISSION_LABELS[p]) : p)).join(', ')}</TableCell>
                  <TableCell>
                    <Badge variant={STATE_TONE[state]}>{t(STATE_LABEL[state])}</Badge>
                    <div className="text-muted-foreground text-xs">
                      {state === 'revoked'
                        ? t('{time} by {name}', { time: dateTime(token.revokedAt), name: token.revokedByName ?? t('unknown') })
                        : t('ends {time}', { time: dateTime(token.expiresAt) })}
                    </div>
                  </TableCell>
                  <TableCell>
                    {dateTime(token.createdAt)}
                    <div className="text-muted-foreground text-xs">{t('by {name}', { name: token.createdByName })}</div>
                  </TableCell>
                  <TableCell>{token.lastUsedAt ? dateTime(token.lastUsedAt) : <span className="text-muted-foreground">{t('Never')}</span>}</TableCell>
                  <TableCell>
                    {state === 'active' && (
                      <Button variant="outline" size="sm" onClick={() => setRevoking(token)} aria-label={t('Revoke token {name}', { name: token.name })}>
                        {t('Revoke')}
                      </Button>
                    )}
                  </TableCell>
                </TableRow>
              );
            })}
          </TableBody>
        </Table>
      ) : null}
      {revoking && <RevokeDialog token={revoking} onClose={() => setRevoking(null)} onDone={list.reload} />}
    </section>
  );
}

function CreateForm({ offered, onCreated }: { offered: TokenPermission[]; onCreated: (t: CreatedApiToken) => void }) {
  const [name, setName] = useState('');
  const [days, setDays] = useState('90');
  const [chosen, setChosen] = useState<Set<TokenPermission>>(new Set());
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  function toggle(p: TokenPermission) {
    setChosen((c) => {
      const next = new Set(c);
      if (next.has(p)) next.delete(p); else next.add(p);
      return next;
    });
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = tokenNameProblem(name) ?? daysProblem(days) ?? (chosen.size === 0 ? t('Choose at least one permission.') : null);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      const token = await integrations.createApiToken(name.trim(), offered.filter((p) => chosen.has(p)), Number(days.trim()));
      setName('');
      setChosen(new Set());
      setBusy(false);
      onCreated(token);
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.code === 'too_many'
        ? t('This organization already has 20 active tokens. Revoke one first.')
        : describeError(failure));
      setBusy(false);
    }
  }

  if (offered.length === 0) {
    return <Alert as="p" variant="info" className="mb-4">{t('You hold none of the permissions a token can be given.')}</Alert>;
  }

  return (
    <Card as="form" className="mb-5 grid gap-3" onSubmit={onSubmit} noValidate aria-label={t('Create API token')}>
      <div className="flex flex-wrap items-end gap-3 [&>label]:mb-0">
        <Field className="min-w-56 flex-1">
          <span>{t('Name')}</span>
          <Input name="name" maxLength={100} value={name} onChange={(e) => setName(e.target.value)}
            placeholder={t('For example: Power BI report')} />
        </Field>
        <Field>
          <span>{t('Valid for (days)')}</span>
          <Input name="days" inputMode="numeric" value={days} onChange={(e) => setDays(e.target.value)} className="w-28" />
        </Field>
      </div>
      <fieldset className="grid gap-1.5">
        <legend className="mb-1 text-sm font-medium">{t('Permissions')}</legend>
        {offered.map((p) => (
          <label key={p} className="flex items-center gap-2 text-sm">
            <Checkbox checked={chosen.has(p)} onChange={() => toggle(p)} />
            {PERMISSION_LABELS[p] ? t(PERMISSION_LABELS[p]) : p}
          </label>
        ))}
      </fieldset>
      {problem && <FormError>{problem}</FormError>}
      <div>
        <Button type="submit" disabled={busy}>{busy ? t('Creating…') : t('Create token')}</Button>
      </div>
    </Card>
  );
}

function Reveal({ token, onDone }: { token: CreatedApiToken; onDone: () => void }) {
  const toast = useToast();
  const [copied, setCopied] = useState(false);

  async function copy() {
    try {
      await navigator.clipboard.writeText(token.value);
      setCopied(true);
      toast('success', t('Copied to the clipboard.'));
    } catch {
      toast('error', t('Copying failed. Select the token and copy it by hand.'));
    }
  }

  return (
    <Card as="section" className="mb-5 border-warning/40 ring-4 ring-warning/10" aria-labelledby="token-reveal-title">
      <h3 id="token-reveal-title">{t('New API token “{name}”', { name: token.name })}</h3>
      <Alert as="p" variant="warning" role="alert">
        {t("Copy this token now. It is shown only this once; ClassGuard stores only a fingerprint. Whoever has it can read this organization's data with its permissions until {time} or until it is revoked.", { time: dateTime(token.expiresAt) })}
      </Alert>
      <div className="my-4 flex flex-wrap items-center gap-2.5 rounded-lg border bg-muted/40 p-2">
        <code className="rounded-md border bg-card px-3 py-1.5 font-mono text-sm break-all select-all" aria-label={t('Token value')}>{token.value}</code>
        <Button variant="outline" size="sm" onClick={copy}>{copied ? t('Copied') : t('Copy token')}</Button>
      </div>
      <div className="flex justify-end">
        <Button onClick={onDone}>{t('I have copied it; hide')}</Button>
      </div>
    </Card>
  );
}

function RevokeDialog({ token, onClose, onDone }: { token: ApiToken; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onRevoke() {
    setBusy(true);
    setError(null);
    try {
      await integrations.revokeApiToken(token.id);
      toast('success', t('Token revoked. Programs using it are refused from now on.'));
      onDone();
      onClose();
    } catch (failure) {
      setError(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Revoke API token')} onClose={onClose} busy={busy}>
      <p>
        {rich(t('Revoke the token {name}? Every program that uses it is refused at once. This cannot be undone.'), {
          name: <strong>{token.name}</strong>,
        })}
      </p>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>{t('Keep token')}</Button>
        <Button variant="destructive" onClick={onRevoke} disabled={busy}>{busy ? t('Revoking…') : t('Revoke token')}</Button>
      </div>
    </Dialog>
  );
}

const METHODS = ['get', 'post', 'put', 'patch', 'delete'] as const;

/** Map 19.2: the routes of this build from GET /api/v1/api-description, filterable by text. */
function ApiReferenceSection() {
  const [open, setOpen] = useState(false);
  return (
    <section aria-labelledby="reference-title">
      <h2 id="reference-title">{t('API reference')}</h2>
      <p className="text-muted-foreground mb-3 text-sm">
        {rich(t('Every route is under {v1} and every answer carries {version}. A change that breaks callers gets {v2}; {v1} then stays at least 12 months and announces its end with the {deprecation} and {sunset} headers.'), {
          v1: <code>/api/v1</code>,
          version: <code>API-Version: 1</code>,
          v2: <code>/api/v2</code>,
          deprecation: <code>Deprecation</code>,
          sunset: <code>Sunset</code>,
        })}
      </p>
      {open ? <ApiReference /> : <Button variant="outline" onClick={() => setOpen(true)}>{t('Show the API reference')}</Button>}
    </section>
  );
}

function ApiReference() {
  const description = useLoad((signal) => integrations.apiDescription(signal), []);
  const [filter, setFilter] = useState('');
  const routes = useMemo(() => {
    const paths = description.data?.paths ?? {};
    const all: { method: string; path: string; summary: string }[] = [];
    for (const [path, item] of Object.entries(paths)) {
      if (!path.startsWith('/api/')) continue;
      for (const method of METHODS) {
        const op = item[method];
        if (op) all.push({ method: method.toUpperCase(), path, summary: op.summary ?? '' });
      }
    }
    const f = filter.trim().toLowerCase();
    return f ? all.filter((r) => `${r.method} ${r.path} ${r.summary}`.toLowerCase().includes(f)) : all;
  }, [description.data, filter]);

  if (description.loading && !description.data) return <Loading label={t('Loading the API reference')} />;
  if (description.error) return <ErrorState message={describeError(description.error)} onRetry={description.reload} />;
  return (
    <>
      <div className="mb-3 flex flex-wrap items-end gap-3 [&>label]:mb-0">
        <Field className="min-w-64">
          <span>{t('Filter routes')}</span>
          <Input value={filter} onChange={(e) => setFilter(e.target.value)} placeholder={t('For example: devices')} />
        </Field>
        <span className="text-muted-foreground text-sm">
          {description.data?.info?.title} {description.data?.info?.version} · {t('{count} routes', { count: routes.length })}
        </span>
      </div>
      <Table aria-label={t('API routes')}>
        <TableHeader>
          <TableRow>
            <TableHead scope="col">{t('Method')}</TableHead>
            <TableHead scope="col">{t('Path')}</TableHead>
            <TableHead scope="col">{t('Summary')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {routes.map((r) => (
            <TableRow key={`${r.method} ${r.path}`}>
              <TableCell><Badge variant={r.method === 'GET' ? 'info' : 'neutral'}>{r.method}</Badge></TableCell>
              <TableCell className="font-mono text-xs">{r.path}</TableCell>
              <TableCell className="text-sm">{r.summary}</TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </>
  );
}
