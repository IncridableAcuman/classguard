import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

/**
 * Unwanted software (APP-01, application map 9.6): name patterns of programs the organization does not want, and
 * the computers where the agent reported a matching program. Detection only: nothing is blocked or removed.
 */
export function UnwantedSoftwarePage() {
  const { can } = useAuth();
  const manage = can('policy.manage');
  const toast = useToast();
  const patterns = useLoad((signal) => api.unwantedSoftware(signal), []);
  const findings = useLoad((signal) => api.unwantedFindings(signal), []);
  const [busy, setBusy] = useState<string | null>(null);

  function reload() {
    patterns.reload();
    findings.reload();
  }

  async function remove(id: string, pattern: string) {
    setBusy(id);
    try {
      await api.removeUnwantedSoftware(id);
      toast('success', `"${pattern}" removed from the list.`);
      reload();
    } catch (failure) {
      toast('error', describeError(failure));
    } finally {
      setBusy(null);
    }
  }

  return (
    <section aria-labelledby="unwanted-title">
      <PageHeader>
        <div>
          <h1 id="unwanted-title">Unwanted software</h1>
          <p className="text-muted-foreground">
            Find games and other programs that should not be on school computers. ClassGuard only shows where they
            are installed; it does not block or remove them.
          </p>
        </div>
      </PageHeader>
      {manage && <AddForm onAdded={reload} />}
      <Card as="section" className="mt-5" aria-labelledby="patterns-title">
        <h2 id="patterns-title">Listed programs</h2>
        {patterns.loading && !patterns.data ? (
          <Loading label="Loading the list" />
        ) : patterns.error ? (
          <ErrorState message={describeError(patterns.error)} onRetry={patterns.reload} />
        ) : (patterns.data?.items.length ?? 0) === 0 ? (
          <EmptyState title="Nothing listed yet">
            {manage ? 'Add a part of a program name, for example "Roblox" or "Steam".' : null}
          </EmptyState>
        ) : (
          <Table wrapClassName="mt-3">
            <TableHeader>
              <TableRow>
                <TableHead scope="col">Name contains</TableHead>
                <TableHead scope="col">Note</TableHead>
                <TableHead scope="col">Computers</TableHead>
                <TableHead scope="col">Added by</TableHead>
                {manage && <TableHead scope="col"><span className="sr-only">Actions</span></TableHead>}
              </TableRow>
            </TableHeader>
            <TableBody>
              {patterns.data?.items.map((p) => (
                <TableRow key={p.id}>
                  <TableCell>{p.pattern}</TableCell>
                  <TableCell>{p.note ?? '—'}</TableCell>
                  <TableCell>{p.devices}</TableCell>
                  <TableCell>{p.createdByName}</TableCell>
                  {manage && (
                    <TableCell>
                      <Button variant="outline" size="sm" disabled={busy === p.id}
                        aria-label={`Remove ${p.pattern}`} onClick={() => remove(p.id, p.pattern)}>
                        Remove
                      </Button>
                    </TableCell>
                  )}
                </TableRow>
              ))}
            </TableBody>
          </Table>
        )}
      </Card>
      <Card as="section" className="mt-5" aria-labelledby="findings-title">
        <h2 id="findings-title">Found on computers</h2>
        {findings.loading && !findings.data ? (
          <Loading label="Loading findings" />
        ) : findings.error ? (
          <ErrorState message={describeError(findings.error)} onRetry={findings.reload} />
        ) : (findings.data?.items.length ?? 0) === 0 ? (
          <p className="text-muted-foreground" data-testid="findings-none">
            No listed program was found on the computers you can see. Lists come from the agent's daily inventory.
          </p>
        ) : (
          <>
            <Table wrapClassName="mt-3">
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">Computer</TableHead>
                  <TableHead scope="col">Program</TableHead>
                  <TableHead scope="col">Version</TableHead>
                  <TableHead scope="col">Matches</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {findings.data?.items.map((f) => (
                  <TableRow key={`${f.deviceId}\u0000${f.program}\u0000${f.version ?? ''}\u0000${f.patternId}`}>
                    <TableCell><Link to={`/devices/${f.deviceId}`}>{f.deviceName}</Link></TableCell>
                    <TableCell>{f.program}</TableCell>
                    <TableCell>{f.version ?? '—'}</TableCell>
                    <TableCell>{f.pattern}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
            {findings.data?.truncated && (
              <p className="text-muted-foreground text-sm">Only the first findings are shown. Narrow the list.</p>
            )}
          </>
        )}
      </Card>
    </section>
  );
}

function AddForm({ onAdded }: { onAdded: () => void }) {
  const toast = useToast();
  const [pattern, setPattern] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const p = pattern.trim();
    if (p.length < 2) {
      setError('Enter at least 2 characters of the program name.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await api.addUnwantedSoftware(p, note.trim() || null);
      toast('success', `"${p}" added to the list.`);
      setPattern('');
      setNote('');
      onAdded();
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'already_exists'
        ? 'This name is already listed.'
        : describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <Card as="form" className="mt-5 flex flex-wrap items-end gap-2" onSubmit={onSubmit} aria-label="Add a program"
      noValidate>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        Program name contains
        <Input className="w-64" value={pattern} onChange={(e) => setPattern(e.target.value)} maxLength={100}
          disabled={busy} />
      </label>
      <label className="flex flex-col gap-1.5 text-sm font-medium">
        Note (optional)
        <Input className="w-72" value={note} onChange={(e) => setNote(e.target.value)} maxLength={200}
          disabled={busy} />
      </label>
      <Button type="submit" disabled={busy}>{busy ? 'Adding…' : 'Add to list'}</Button>
      {error && <FormError className="basis-full">{error}</FormError>}
    </Card>
  );
}
