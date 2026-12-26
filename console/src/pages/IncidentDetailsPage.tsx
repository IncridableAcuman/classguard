import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router';
import { ApiError, describeError } from '../api/client';
import { incidentsApi, type IncidentSeverity, type IncidentState } from '../api/incidents';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { useToast } from '../components/Toasts';
import { dateTime } from '../format';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Textarea } from '../components/ui/textarea';
import { eventLabel, INCIDENT_STATES, SEVERITIES, SeverityBadge, StateBadge } from './IncidentsPage';

/** One security incident (device map 13.15): state and severity can be changed, notes added; every step is audited. */
export function IncidentDetailsPage() {
  const { id = '' } = useParams();
  const toast = useToast();
  const load = useLoad((signal) => incidentsApi.get(id, signal), [id]);
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState('');
  const [noteError, setNoteError] = useState<string | null>(null);
  const incident = load.data;

  async function change(c: { state?: IncidentState; severity?: IncidentSeverity }) {
    if (!incident) return;
    setBusy(true);
    try {
      await incidentsApi.change(incident.id, c, incident.revision);
      toast('success', 'Incident changed.');
    } catch (failure) {
      toast('error', failure instanceof ApiError && failure.code === 'revision_conflict'
        ? 'Someone else changed this incident. It is reloaded.'
        : describeError(failure));
    } finally {
      setBusy(false);
      load.reload();
    }
  }

  async function addNote(e: FormEvent) {
    e.preventDefault();
    if (!incident) return;
    if (!note.trim()) {
      setNoteError('Write the note first.');
      return;
    }
    setBusy(true);
    setNoteError(null);
    try {
      await incidentsApi.addNote(incident.id, note.trim());
      setNote('');
      load.reload();
    } catch (failure) {
      setNoteError(describeError(failure));
    } finally {
      setBusy(false);
    }
  }

  if (load.loading && !incident) return <Loading label="Loading incident" />;
  if (load.error || !incident) {
    return <ErrorState message={load.error ? describeError(load.error) : 'Not found.'} onRetry={load.reload} />;
  }

  return (
    <section aria-labelledby="incident-title">
      <p className="text-sm"><Link to="/incidents">← Security incidents</Link></p>
      <PageHeader>
        <div>
          <h1 id="incident-title">{incident.title}</h1>
          <p className="flex flex-wrap items-center gap-2 text-muted-foreground">
            <StateBadge state={incident.state} />
            <SeverityBadge severity={incident.severity} />
            <span>Opened {dateTime(incident.openedAt)} by {incident.openedByName}</span>
            {incident.closedAt && <span>· closed {dateTime(incident.closedAt)}</span>}
          </p>
        </div>
      </PageHeader>
      <div className="grid gap-5 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <h2>Description</h2>
          <p className="whitespace-pre-line">
            {incident.description ?? <span className="text-muted-foreground">No description.</span>}
          </p>
          {incident.sourceAction && (
            <p className="text-sm text-muted-foreground">
              From the security event “{eventLabel(incident.sourceAction)}” of {dateTime(incident.sourceTime)}
              {incident.sourceEventId && <> (<Link to="/audit">audit log</Link>)</>}.
            </p>
          )}
          <h2>Notes</h2>
          {incident.notes.length === 0 ? (
            <p className="text-muted-foreground">No notes yet.</p>
          ) : (
            <ol className="mb-4 space-y-3" aria-label="Notes">
              {incident.notes.map((n) => (
                <li key={n.id} className="rounded-lg border p-3">
                  <div className="text-xs text-muted-foreground">{dateTime(n.writtenAt)} · {n.authorName}</div>
                  <div className="whitespace-pre-line">{n.text}</div>
                </li>
              ))}
            </ol>
          )}
          <form onSubmit={addNote} aria-label="Add note">
            <Field>
              <span>New note</span>
              <Textarea value={note} maxLength={4000} onChange={(e) => setNote(e.target.value)} />
            </Field>
            {noteError && <FormError>{noteError}</FormError>}
            <Button type="submit" disabled={busy}>Add note</Button>
          </form>
        </Card>
        <Card>
          <h2>Handling</h2>
          <Field>
            <span>State</span>
            <NativeSelect value={incident.state} disabled={busy}
              onChange={(e) => change({ state: e.target.value as IncidentState })}>
              {INCIDENT_STATES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
            </NativeSelect>
          </Field>
          <Field>
            <span>Severity</span>
            <NativeSelect value={incident.severity} disabled={busy}
              onChange={(e) => change({ severity: e.target.value as IncidentSeverity })}>
              {SEVERITIES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
            </NativeSelect>
          </Field>
          <p className="text-xs text-muted-foreground">
            Last change {dateTime(incident.changedAt)} by {incident.changedByName}. Every change is in the audit log.
          </p>
        </Card>
      </div>
    </section>
  );
}
