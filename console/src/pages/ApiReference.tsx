import { Fragment, useMemo, useState, type ReactNode } from 'react';
import { describeError } from '../api/client';
import { integrations, type ApiDescription, type OpenApiOperation, type OpenApiSchema } from '../api/integrations';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { L, t } from '../i18n';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

/**
 * Map 18.8 (D-234): the API documentation of an organization's console. A short guide for other programs, and the
 * reference of this build from GET /api/v1/api-description: every route with what it needs (permission, whether an
 * API token may call it), its parameters, request fields and answers, and the whole description as a file.
 */

const METHODS = ['get', 'post', 'put', 'patch', 'delete'] as const;

function rich(text: string, parts: Record<string, ReactNode>): ReactNode {
  return text.split(/(\{\w+\})/).map((piece, i) => {
    const name = /^\{(\w+)\}$/.exec(piece)?.[1];
    return <Fragment key={i}>{name && name in parts ? parts[name] : piece}</Fragment>;
  });
}

const ERRORS: { status: number; code: string; meaning: string }[] = [
  { status: 401, code: 'token_refused', meaning: L('The token is unknown, revoked or expired.') },
  { status: 403, code: 'token_not_allowed', meaning: L('Tokens cannot call this route: they only read, never change.') },
  { status: 403, code: 'permission_missing', meaning: L('The token was not given the permission this route needs.') },
  { status: 422, code: 'invalid_value', meaning: L('A value is wrong; field names it.') },
  { status: 429, code: 'limit_reached', meaning: L('More than 300 requests in a minute; wait the seconds in Retry-After.') },
];

/** How another program reads ClassGuard: token, header, pages, limits and errors. */
export function ApiGuideSection() {
  const origin = typeof window === 'undefined' ? 'https://classguard.example' : window.location.origin;
  return (
    <section aria-labelledby="api-guide-title" className="mb-8">
      <h2 id="api-guide-title">{t('Getting started with the API')}</h2>
      <Card>
        <ol className="list-decimal space-y-3 pl-5 text-sm">
          <li>{t('Create a token above and give it only the permissions the program needs. Copy the value: it is shown once.')}</li>
          <li>
            {rich(t('Send the token in the {header} header of every request:'), { header: <code>Authorization</code> })}
            <pre className="mt-2 overflow-x-auto rounded-md bg-muted p-3 text-xs" data-testid="api-example">
              {`curl -H "Authorization: Bearer cg_..." ${origin}/api/v1/devices`}
            </pre>
          </li>
          <li>
            {rich(t('Lists come in pages: send {next} of an answer as {cursor} to read the next page, and {limit} for the page size.'), {
              next: <code>nextCursor</code>,
              cursor: <code>cursor</code>,
              limit: <code>limit</code>,
            })}
          </li>
          <li>{t('A token only reads. In the reference below, routes marked "Token" accept it, and each route names the permission it needs.')}</li>
          <li>
            {rich(t('Every error answer is JSON with {code} and {message}; give {requestId} when you ask for help.'), {
              code: <code>code</code>,
              message: <code>message</code>,
              requestId: <code>requestId</code>,
            })}
          </li>
        </ol>
        <Table aria-label={t('Common errors')} className="mt-4">
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Status')}</TableHead>
              <TableHead scope="col">{t('Code')}</TableHead>
              <TableHead scope="col">{t('Meaning')}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {ERRORS.map((e) => (
              <TableRow key={e.code}>
                <TableCell>{e.status}</TableCell>
                <TableCell className="font-mono text-xs">{e.code}</TableCell>
                <TableCell className="text-sm">{t(e.meaning)}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </Card>
    </section>
  );
}

interface Route {
  method: string;
  path: string;
  op: OpenApiOperation;
}

/** Follows a local {@code $ref} (#/components/...); anything else is returned as it is. */
function resolve<T>(doc: ApiDescription, value: T | { $ref?: string } | undefined): T | undefined {
  let current: unknown = value;
  for (let depth = 0; depth < 10; depth++) {
    const ref = (current as { $ref?: string } | undefined)?.$ref;
    if (!ref || !ref.startsWith('#/')) break;
    current = ref.slice(2).split('/').reduce<unknown>((node, key) => (node as Record<string, unknown> | undefined)?.[key], doc);
  }
  return current as T | undefined;
}

/** A short type text: "string (uuid)", "array of Device", "one of a, b". */
function typeText(doc: ApiDescription, schema: OpenApiSchema | undefined): string {
  if (!schema) return '';
  if (schema.$ref) return schema.$ref.split('/').pop() ?? '';
  const resolved = resolve<OpenApiSchema>(doc, schema) ?? schema;
  if (resolved.enum) return t('one of {values}', { values: resolved.enum.map((v) => (v === null ? 'null' : String(v))).join(', ') });
  const type = Array.isArray(resolved.type) ? resolved.type.join(' | ') : (resolved.type ?? (resolved.oneOf || resolved.anyOf ? 'object' : ''));
  if (type.startsWith('array') && resolved.items) return t('array of {type}', { type: typeText(doc, resolved.items) });
  return resolved.format ? `${type} (${resolved.format})` : type;
}

/** The fields of an object schema, or of the items of an array schema. */
function fields(doc: ApiDescription, schema: OpenApiSchema | undefined) {
  let s = resolve<OpenApiSchema>(doc, schema);
  if (s?.items && !s.properties) s = resolve<OpenApiSchema>(doc, s.items);
  if (!s?.properties) return [];
  const required = new Set(s.required ?? []);
  return Object.entries(s.properties).map(([name, value]) => ({
    name,
    type: typeText(doc, value),
    required: required.has(name),
    description: resolve<OpenApiSchema>(doc, value)?.description ?? '',
  }));
}

function accessText(op: OpenApiOperation): string {
  const a = op['x-classguard-access'];
  if (!a) return '';
  const base = a.access === 'permission' ? t('Needs the permission {permission}', { permission: a.permission ?? '' })
    : a.access === 'session' ? t('Any signed-in user')
      : a.access === 'open' ? t('No sign-in') : t('Only the agent on a computer');
  const extra = [a.wholeOrganization ? t('the whole organization') : '', a.verification ? t('a fresh verification') : '']
    .filter(Boolean);
  return extra.length ? `${base}; ${t('also needs')} ${extra.join(', ')}` : base;
}

function RouteDetails({ doc, route }: { doc: ApiDescription; route: Route }) {
  const { op } = route;
  const params = (op.parameters ?? []).map((p) => resolve<NonNullable<OpenApiOperation['parameters']>[number]>(doc, p))
    .filter((p): p is NonNullable<typeof p> => !!p && !!p.name);
  const body = resolve<NonNullable<OpenApiOperation['requestBody']>>(doc, op.requestBody);
  const bodyFields = fields(doc, body?.content?.['application/json']?.schema);
  const responses = Object.entries(op.responses ?? {});
  return (
    <div className="space-y-3 py-2 text-sm" data-testid="route-details">
      {op.description && <p className="whitespace-pre-line text-muted-foreground">{op.description}</p>}
      {op['x-classguard-access'] && (
        <p>
          <strong>{t('Access')}:</strong> {accessText(op)}.{' '}
          {op['x-classguard-access'].apiToken
            ? <Badge variant="success">{t('An API token may call it')}</Badge>
            : <Badge variant="neutral">{t('Not for API tokens')}</Badge>}
        </p>
      )}
      {params.length > 0 && (
        <FieldTable title={t('Parameters')} rows={params.map((p) => ({
          name: p.name ?? '', where: p.in ?? '', type: typeText(doc, p.schema), required: !!p.required,
          description: p.description ?? '',
        }))} />
      )}
      {bodyFields.length > 0 && (
        <FieldTable title={t('Request fields (JSON)')} rows={bodyFields.map((f) => ({ ...f, where: 'body' }))} />
      )}
      {responses.length > 0 && (
        <div>
          <h3 className="text-sm font-medium">{t('Answers')}</h3>
          <ul className="space-y-1">
            {responses.map(([status, raw]) => {
              const answer = resolve<{ description?: string; content?: Record<string, { schema?: OpenApiSchema }> }>(doc, raw);
              const answerFields = status.startsWith('2') ? fields(doc, answer?.content?.['application/json']?.schema) : [];
              return (
                <li key={status}>
                  <code>{status}</code> {answer?.description}
                  {answerFields.length > 0 && (
                    <span className="block pl-6 font-mono text-xs text-muted-foreground">
                      {answerFields.map((f) => `${f.name}: ${f.type}`).join(' · ')}
                    </span>
                  )}
                </li>
              );
            })}
          </ul>
        </div>
      )}
    </div>
  );
}

function FieldTable({ title, rows }: {
  title: string;
  rows: { name: string; where: string; type: string; required: boolean; description: string }[];
}) {
  return (
    <div>
      <h3 className="text-sm font-medium">{title}</h3>
      <Table aria-label={title}>
        <TableHeader>
          <TableRow>
            <TableHead scope="col">{t('Name')}</TableHead>
            <TableHead scope="col">{t('In')}</TableHead>
            <TableHead scope="col">{t('Type')}</TableHead>
            <TableHead scope="col">{t('Required')}</TableHead>
            <TableHead scope="col">{t('Description')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {rows.map((r) => (
            <TableRow key={`${r.where} ${r.name}`}>
              <TableCell className="font-mono text-xs">{r.name}</TableCell>
              <TableCell className="text-xs">{r.where}</TableCell>
              <TableCell className="font-mono text-xs">{r.type}</TableCell>
              <TableCell className="text-xs">{r.required ? t('yes') : t('no')}</TableCell>
              <TableCell className="text-xs">{r.description}</TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </div>
  );
}

/** Saves the description as JSON, for Postman, Swagger UI or a code generator. */
function download(doc: ApiDescription) {
  const blob = new Blob([JSON.stringify(doc, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = `classguard-api-v${doc.info?.version ?? '1'}.json`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

/** The routes of this build, filterable; a route opens to its details. */
export function ApiReference() {
  const description = useLoad((signal) => integrations.apiDescription(signal), []);
  const [filter, setFilter] = useState('');
  const [tokensOnly, setTokensOnly] = useState(false);
  const [open, setOpen] = useState<string | null>(null);
  const doc = description.data;
  const routes = useMemo(() => {
    const all: Route[] = [];
    for (const [path, item] of Object.entries(doc?.paths ?? {})) {
      if (!path.startsWith('/api/')) continue;
      for (const method of METHODS) {
        const op = item[method];
        if (op) all.push({ method: method.toUpperCase(), path, op });
      }
    }
    const f = filter.trim().toLowerCase();
    return all.filter((r) => (!tokensOnly || r.op['x-classguard-access']?.apiToken)
      && (!f || `${r.method} ${r.path} ${r.op.summary ?? ''} ${r.op['x-classguard-access']?.permission ?? ''}`
        .toLowerCase().includes(f)));
  }, [doc, filter, tokensOnly]);

  if (description.loading && !doc) return <Loading label={t('Loading the API reference')} />;
  if (description.error) return <ErrorState message={describeError(description.error)} onRetry={description.reload} />;
  if (!doc) return null;
  return (
    <>
      <div className="mb-3 flex flex-wrap items-end gap-3 [&>label]:mb-0">
        <Field className="min-w-64">
          <span>{t('Filter routes')}</span>
          <Input value={filter} onChange={(e) => setFilter(e.target.value)} placeholder={t('For example: devices')} />
        </Field>
        <label className="flex items-center gap-2 text-sm">
          <input type="checkbox" checked={tokensOnly} onChange={(e) => setTokensOnly(e.target.checked)} />
          {t('Only routes for API tokens')}
        </label>
        <Button variant="outline" onClick={() => download(doc)}>{t('Download the description (JSON)')}</Button>
        <span className="text-muted-foreground text-sm">
          {doc.info?.title} {doc.info?.version} · {t('{count} routes', { count: routes.length })}
        </span>
      </div>
      <Table aria-label={t('API routes')}>
        <TableHeader>
          <TableRow>
            <TableHead scope="col">{t('Method')}</TableHead>
            <TableHead scope="col">{t('Path')}</TableHead>
            <TableHead scope="col">{t('Summary')}</TableHead>
            <TableHead scope="col">{t('Permission')}</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {routes.map((r) => {
            const key = `${r.method} ${r.path}`;
            const access = r.op['x-classguard-access'];
            return (
              <Fragment key={key}>
                <TableRow>
                  <TableCell><Badge variant={r.method === 'GET' ? 'info' : 'neutral'}>{r.method}</Badge></TableCell>
                  <TableCell className="font-mono text-xs">
                    <button type="button" className="text-left underline-offset-2 hover:underline" aria-expanded={open === key}
                      aria-label={t('Details of {route}', { route: key })} onClick={() => setOpen(open === key ? null : key)}>
                      {r.path}
                    </button>
                  </TableCell>
                  <TableCell className="text-sm">{r.op.summary ?? ''}</TableCell>
                  <TableCell className="text-xs">
                    {access?.permission && <code>{access.permission}</code>}
                    {access?.apiToken && <Badge variant="success" className="ml-2">{t('Token')}</Badge>}
                  </TableCell>
                </TableRow>
                {open === key && (
                  <TableRow>
                    <TableCell colSpan={4}><RouteDetails doc={doc} route={r} /></TableCell>
                  </TableRow>
                )}
              </Fragment>
            );
          })}
        </TableBody>
      </Table>
    </>
  );
}
