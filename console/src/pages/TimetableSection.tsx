import { useState } from 'react';
import { Link } from 'react-router';
import { api } from '../api/endpoints';
import { ApiError, describeError } from '../api/client';
import type { NewLesson, Timetable } from '../api/types';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { Dialog } from '../components/Dialog';
import { useToast } from '../components/Toasts';
import { FormError } from '../components/ui/alert';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { NativeSelect } from '../components/ui/native-select';
import { PageActions } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

export const WEEKDAYS = ['', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];

/** Adds minutes to HH:MM, at most 23:59. */
function later(time: string, minutes: number): string {
  const [h = 0, m = 0] = time.split(':').map(Number);
  const total = Math.min(h * 60 + m + minutes, 23 * 60 + 59);
  return `${String(Math.floor(total / 60)).padStart(2, '0')}:${String(total % 60).padStart(2, '0')}`;
}

/** Turns a refused field of a timetable change into a sentence that names the lesson. */
export function lessonProblem(failure: unknown, lessons: NewLesson[]): string | null {
  if (!(failure instanceof ApiError) || !failure.field) return null;
  const m = /^lessons\[(\d+)\](?:\.(\w+))?$/.exec(failure.field);
  if (!m) return null;
  const n = Number(m[1]);
  const lesson = lessons[n - 1];
  const name = lesson ? `Lesson ${n} (${WEEKDAYS[lesson.weekday] ?? '?'} ${lesson.start}–${lesson.end})` : `Lesson ${n}`;
  if (failure.code === 'state_conflict') return `${name}: publish a version of its rule set first.`;
  switch (m[2]) {
    case undefined: return `${name} overlaps another lesson on the same day.`;
    case 'end': return `${name}: the end must be after the start, on the same day.`;
    case 'start': return `${name}: the start is not a time.`;
    case 'weekday': return `${name}: choose a weekday.`;
    case 'ruleSetId': return `${name}: choose a published rule set that is not archived.`;
    default: return null;
  }
}

/**
 * The weekly lesson timetable of a room (classroom track C-3): which website rule set applies now, outside lessons
 * (the room's rule set) and during each lesson. The computers follow it themselves once the agent applies rules.
 */
export function TimetableSection({ roomId, manage }: { roomId: string; manage: boolean }) {
  const timetable = useLoad((signal) => api.timetable(roomId, signal), [roomId]);
  const [editing, setEditing] = useState(false);
  const t = timetable.data;

  return (
    <Card as="section" className="mt-5" aria-labelledby="timetable-title">
      <CardHeader>
        <h2 id="timetable-title">Lesson timetable</h2>
        {manage && t && (
          <Button variant="outline" onClick={() => setEditing(true)}>Edit timetable…</Button>
        )}
      </CardHeader>
      {timetable.loading && !t ? (
        <Loading label="Loading timetable" />
      ) : timetable.error ? (
        <ErrorState message={describeError(timetable.error)} onRetry={timetable.reload} />
      ) : t ? (
        <>
          <p data-testid="timetable-now">
            <strong>Now:</strong>{' '}
            {t.now.ruleSet ? <Link to={`/site-rules/${t.now.ruleSet.id}`}>{t.now.ruleSet.name}</Link> : 'no website rules'}
            {t.now.lesson ? ' (lesson)' : ' (outside lessons)'}
            {t.now.until ? ` until ${t.now.until}` : ''}
          </p>
          <p className="text-muted-foreground" data-testid="room-site-rules">
            Website rules outside lessons:{' '}
            {t.outsideLessons ? <Link to={`/site-rules/${t.outsideLessons.id}`}>{t.outsideLessons.name}</Link> : 'none'}
            {' · '}Time zone {t.timeZone}
          </p>
          {t.lessons.length === 0 ? (
            <p className="text-muted-foreground">No lessons. Add lessons to apply other website rules during them.</p>
          ) : (
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">Day</TableHead>
                  <TableHead scope="col">Time</TableHead>
                  <TableHead scope="col">Website rules</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {t.lessons.map((l) => (
                  <TableRow key={l.id} aria-current={t.now.lesson === l.id ? 'true' : undefined}>
                    <TableCell>{WEEKDAYS[l.weekday]}</TableCell>
                    <TableCell>{l.start}–{l.end}</TableCell>
                    <TableCell><Link to={`/site-rules/${l.ruleSet.id}`}>{l.ruleSet.name}</Link></TableCell>
                  </TableRow>
                ))}
              </TableBody>
          </Table>
          )}
        </>
      ) : null}
      {editing && t && (
        <TimetableDialog timetable={t} onClose={() => setEditing(false)} onDone={timetable.replace} />
      )}
    </Card>
  );
}

function TimetableDialog({ timetable, onClose, onDone }: {
  timetable: Timetable;
  onClose: () => void;
  onDone: (t: Timetable) => void;
}) {
  const toast = useToast();
  const sets = useLoad((signal) => api.siteRules(signal), []);
  const published = (sets.data?.items ?? []).filter((s) => s.currentVersion !== null);
  const [rows, setRows] = useState<NewLesson[]>(timetable.lessons.map((l) => ({
    weekday: l.weekday, start: l.start, end: l.end, ruleSetId: l.ruleSet.id,
  })));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  function change(index: number, patch: Partial<NewLesson>) {
    setRows(rows.map((r, i) => (i === index ? { ...r, ...patch } : r)));
  }

  function add() {
    const last = rows[rows.length - 1];
    const start = last ? later(last.end, 5) : '08:30';
    setRows([...rows, {
      weekday: last?.weekday ?? 1, start, end: later(start, 45), ruleSetId: last?.ruleSetId ?? published[0]?.id ?? '',
    }]);
  }

  function copyMonday() {
    const monday = rows.filter((r) => r.weekday === 1);
    const others = rows.filter((r) => r.weekday === 6 || r.weekday === 7);
    setRows([...monday, ...[2, 3, 4, 5].flatMap((d) => monday.map((r) => ({ ...r, weekday: d }))), ...others]);
  }

  async function onSave() {
    setError(null);
    const missing = rows.findIndex((r) => !r.ruleSetId);
    if (missing >= 0) {
      setError(`Lesson ${missing + 1}: choose a rule set.`);
      return;
    }
    setBusy(true);
    try {
      const saved = await api.replaceTimetable(timetable.roomId, rows, timetable.revision);
      toast('success', 'Timetable saved.');
      onDone(saved);
      onClose();
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? 'Someone else changed this timetable. Close and open it again to see their change.'
        : lessonProblem(failure, rows) ?? describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={`Timetable of ${timetable.roomName}`} onClose={onClose} busy={busy}>
      <p className="text-muted-foreground">Times are in {timetable.timeZone}. Lessons of one day may follow each other but not overlap.</p>
      {sets.loading && !sets.data ? (
        <Loading label="Loading rule sets" />
      ) : published.length === 0 ? (
        <p>Publish a website rule set first; a lesson applies one.</p>
      ) : (
        <Table wrapClassName="shadow-none">
          <TableHeader>
            <TableRow>
              <TableHead scope="col">Day</TableHead>
              <TableHead scope="col">Start</TableHead>
              <TableHead scope="col">End</TableHead>
              <TableHead scope="col">Website rules</TableHead>
              <TableHead scope="col"><span className="sr-only">Remove</span></TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {rows.map((r, i) => (
              <TableRow key={i}>
                <TableCell>
                  <NativeSelect aria-label={`Day of lesson ${i + 1}`} value={r.weekday}
                    onChange={(e) => change(i, { weekday: Number(e.target.value) })}>
                    {[1, 2, 3, 4, 5, 6, 7].map((d) => <option key={d} value={d}>{WEEKDAYS[d]}</option>)}
                  </NativeSelect>
                </TableCell>
                <TableCell>
                  <Input type="time" aria-label={`Start of lesson ${i + 1}`} value={r.start} required
                    onChange={(e) => change(i, { start: e.target.value })} />
                </TableCell>
                <TableCell>
                  <Input type="time" aria-label={`End of lesson ${i + 1}`} value={r.end} required
                    onChange={(e) => change(i, { end: e.target.value })} />
                </TableCell>
                <TableCell>
                  <NativeSelect aria-label={`Rule set of lesson ${i + 1}`} value={r.ruleSetId}
                    onChange={(e) => change(i, { ruleSetId: e.target.value })}>
                    <option value="">Choose…</option>
                    {published.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                  </NativeSelect>
                </TableCell>
                <TableCell>
                  <Button variant="outline" aria-label={`Remove lesson ${i + 1}`}
                    onClick={() => setRows(rows.filter((_, j) => j !== i))}>Remove</Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      <PageActions>
        <Button variant="outline" onClick={add} disabled={busy || published.length === 0}>Add lesson</Button>
        <Button variant="outline" onClick={copyMonday}
          disabled={busy || !rows.some((r) => r.weekday === 1)}>Copy Monday to Tuesday–Friday</Button>
      </PageActions>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>Cancel</Button>
        <Button onClick={onSave} disabled={busy}>
          {busy ? 'Saving…' : 'Save timetable'}
        </Button>
      </div>
    </Dialog>
  );
}
