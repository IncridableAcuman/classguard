import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { L, t } from '../i18n';
import { describeError } from '../api/client';
import { operationsApi, type ServerLogFilter, type ServerLogLine } from '../api/operations';
import { ErrorState, Loading } from '../components/States';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageActions, PageHeader } from '../components/ui/page-header';

const LEVELS: [string, string][] = [
  ['', L('Every level')],
  ['ERROR', L('Errors only')],
  ['WARN', L('Warnings and errors')],
  ['INFO', L('Information and higher')],
  ['DEBUG', L('Debug and higher')],
];

const PAGE = 200;

function levelVariant(level: string): 'danger' | 'warning' | 'info' | 'neutral' {
  if (level === 'ERROR') return 'danger';
  if (level === 'WARN') return 'warning';
  if (level === 'INFO') return 'info';
  return 'neutral';
}

/**
 * Map 18.9 (D-266): the newest log lines of this server for the Platform Operator. The same lines and fields as the
 * host log (permitted fields only); kept in memory, empty after a restart.
 */
export function ServerLogPage() {
  const [filter, setFilter] = useState<ServerLogFilter>({});
  const [older, setOlder] = useState<ServerLogLine[]>([]);
  const [olderMore, setOlderMore] = useState<boolean | null>(null);
  const [olderError, setOlderError] = useState<string | null>(null);
  const [loadingOlder, setLoadingOlder] = useState(false);
  const [live, setLive] = useState(false);
  const load = useLoad((signal) => operationsApi.log({ ...filter, limit: PAGE }, signal), [filter]);
  const page = load.data;

  // A new filter or a refresh starts again from the newest lines.
  useEffect(() => { setOlder([]); setOlderMore(null); setOlderError(null); }, [page]);

  useEffect(() => {
    if (!live) return undefined;
    const timer = window.setInterval(load.reload, 5000);
    return () => window.clearInterval(timer);
  }, [live, load.reload]);

  const lines = page ? [...page.lines, ...older] : [];
  const more = olderMore ?? page?.more ?? false;

  async function loadOlder() {
    const last = lines[lines.length - 1];
    if (!last) return;
    setLoadingOlder(true);
    setOlderError(null);
    try {
      const next = await operationsApi.log({ ...filter, before: last.number, limit: PAGE });
      setOlder((current) => [...current, ...next.lines]);
      setOlderMore(next.more);
    } catch (failure) {
      setOlderError(describeError(failure));
    } finally {
      setLoadingOlder(false);
    }
  }

  function download() {
    const blob = new Blob([lines.map((l) => l.json).join('\n') + '\n'], { type: 'application/x-ndjson' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = `classguard-server-log-${new Date().toISOString().slice(0, 19).replace(/:/g, '-')}.jsonl`;
    a.click();
    URL.revokeObjectURL(url);
  }

  return (
    <section aria-labelledby="server-log-title">
      <PageHeader>
        <div>
          <h1 id="server-log-title">{t('Server log')}</h1>
          <p className="text-muted-foreground">
            {t('The newest lines this server wrote to its log, newest first, with the same fields as the log on the host.')}
          </p>
        </div>
        <PageActions>
          <Button variant="outline" asChild><Link to="/operations">{t('Operations')}</Link></Button>
          <Button variant={live ? 'default' : 'outline'} aria-pressed={live} onClick={() => setLive((v) => !v)}>
            {live ? t('Stop following') : t('Follow')}
          </Button>
          <Button variant="outline" onClick={load.reload} disabled={load.loading}>{t('Refresh')}</Button>
          <Button variant="outline" onClick={download} disabled={lines.length === 0}>{t('Download')}</Button>
        </PageActions>
      </PageHeader>
      <LogFilter onApply={setFilter} />
      {load.loading && !page ? (
        <Loading label={t('Loading the server log')} />
      ) : load.error && !page ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : page ? (
        <>
          <p className="mb-3 text-sm text-muted-foreground" data-testid="log-kept">
            {t('{kept} of at most {capacity} lines kept since {since}. Older lines and lines from before the last start are only in the log on the host.', {
              kept: page.kept, capacity: page.capacity, since: page.keptSince ? dateTime(page.keptSince) : '—',
            })}
          </p>
          {lines.length === 0 ? (
            <Card><p>{t('No line matches the filter.')}</p></Card>
          ) : (
            <Card className="p-0">
              <ol className="divide-y divide-border" aria-label={t('Log lines')} data-testid="log-lines">
                {lines.map((l) => <LogLine key={l.number} line={l} onRequest={(request) => setFilter({ request })} />)}
              </ol>
            </Card>
          )}
          {more && (
            <div className="mt-3">
              <Button variant="outline" onClick={loadOlder} disabled={loadingOlder}>{t('Older lines')}</Button>
            </div>
          )}
          {olderError && <p role="alert" className="mt-2 text-sm text-destructive">{olderError}</p>}
        </>
      ) : null}
    </section>
  );
}

function LogLine({ line, onRequest }: { line: ServerLogLine; onRequest: (request: string) => void }) {
  const [open, setOpen] = useState(false);
  return (
    <li className="px-4 py-2 text-sm" data-testid={`log-line-${line.number}`}>
      <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
        <time dateTime={line.time} className="font-mono text-xs text-muted-foreground">{dateTime(line.time)}</time>
        <Badge variant={levelVariant(line.level)}>{line.level}</Badge>
        <span className="font-mono text-xs text-muted-foreground">{line.logger.replace(/^uz\.classguard\./, '')}</span>
        {line.request && (
          <button type="button" className="font-mono text-xs underline" onClick={() => onRequest(line.request!)}
            title={t('Show only this request')}>
            {line.request.slice(0, 8)}
          </button>
        )}
      </div>
      <p className="mt-1 break-words">{line.message}</p>
      <button type="button" className="mt-1 text-xs text-muted-foreground underline" aria-expanded={open}
        onClick={() => setOpen((v) => !v)}>
        {line.failure ? t('Error details') : t('Whole line')}
      </button>
      {open && <pre className="mt-1 max-h-80 overflow-auto rounded bg-muted p-2 text-xs whitespace-pre-wrap break-all">{pretty(line.json)}</pre>}
    </li>
  );
}

function pretty(json: string): string {
  try {
    return JSON.stringify(JSON.parse(json), null, 2);
  } catch {
    return json;
  }
}

function LogFilter({ onApply }: { onApply: (filter: ServerLogFilter) => void }) {
  const [level, setLevel] = useState('');
  const [text, setText] = useState('');
  const [request, setRequest] = useState('');
  const [problem, setProblem] = useState<string | null>(null);

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    const r = request.trim();
    if (r && !/^[A-Za-z0-9_.:-]{1,100}$/.test(r)) {
      setProblem(t('A request number has letters, digits and dashes, like the number shown with an error message.'));
      return;
    }
    if (text.length > 200) {
      setProblem(t('The text may have at most 200 characters.'));
      return;
    }
    setProblem(null);
    onApply({ level: level || undefined, text: text.trim() || undefined, request: r || undefined });
  }

  return (
    <Card as="form" className="mb-5 grid gap-x-4 sm:grid-cols-4 sm:items-end" onSubmit={onSubmit} noValidate
      aria-label={t('Filter log lines')}>
      <Field>
        <span>{t('Level')}</span>
        <NativeSelect value={level} onChange={(e) => setLevel(e.target.value)}>
          {LEVELS.map(([value, label]) => <option key={value} value={value}>{t(label)}</option>)}
        </NativeSelect>
      </Field>
      <Field>
        <span>{t('Text')}</span>
        <Input value={text} placeholder={t('In the message or source')} onChange={(e) => setText(e.target.value)} />
      </Field>
      <Field>
        <span>{t('Request number')}</span>
        <Input value={request} onChange={(e) => setRequest(e.target.value)} />
      </Field>
      <div className="mb-4 flex flex-wrap gap-2">
        <Button type="submit">{t('Apply')}</Button>
        <Button variant="outline" onClick={() => { setLevel(''); setText(''); setRequest(''); setProblem(null); onApply({}); }}>
          {t('Clear')}
        </Button>
      </div>
      {problem && <p role="alert" className="text-sm text-destructive sm:col-span-4">{problem}</p>}
    </Card>
  );
}
