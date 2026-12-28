import { useRef, useState } from 'react';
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
import { L, t, tc } from '../i18n';

export const WEEKDAYS = ['', L('Monday'), L('Tuesday'), L('Wednesday'), L('Thursday'), L('Friday'), L('Saturday'), L('Sunday')];

/** Adds minutes to HH:MM, at most 23:59. */
/** A lesson being edited, with a key that stays with its row. */
type Row = NewLesson & { key: number };

function lesson({ weekday, start, end, ruleSetId }: Row): NewLesson {
  return { weekday, start, end, ruleSetId };
}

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
  const name = lesson
    ? t('Lesson {n} ({day} {start}–{end})', {
      n, day: WEEKDAYS[lesson.weekday] ? t(WEEKDAYS[lesson.weekday]!) : '?', start: lesson.start, end: lesson.end,
    })
    : t('Lesson {n}', { n });
  if (failure.code === 'state_conflict') return t('{name}: publish a version of its rule set first.', { name });
  switch (m[2]) {
    case undefined: return t('{name} overlaps another lesson on the same day.', { name });
    case 'end': return t('{name}: the end must be after the start, on the same day.', { name });
    case 'start': return t('{name}: the start is not a time.', { name });
    case 'weekday': return t('{name}: choose a weekday.', { name });
    case 'ruleSetId': return t('{name}: choose a published rule set that is not archived.', { name });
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
  const data = timetable.data;

  return (
    <Card as="section" className="mt-5" aria-labelledby="timetable-title">
      <CardHeader>
        <h2 id="timetable-title">{t('Lesson timetable')}</h2>
        {manage && data && (
          <Button variant="outline" onClick={() => setEditing(true)}>{t('Edit timetable…')}</Button>
        )}
      </CardHeader>
      {timetable.loading && !data ? (
        <Loading label={t('Loading timetable')} />
      ) : timetable.error ? (
        <ErrorState message={describeError(timetable.error)} onRetry={timetable.reload} />
      ) : data ? (
        <>
          <p data-testid="timetable-now">
            <strong>{t('Now:')}</strong>{' '}
            {data.now.ruleSet
              ? <Link to={`/site-rules/${data.now.ruleSet.id}`}>{data.now.ruleSet.name}</Link>
              : t('no website rules')}
            {' '}{data.now.lesson ? t('(lesson)') : t('(outside lessons)')}
            {data.now.until ? ` ${t('until {time}', { time: data.now.until })}` : ''}
          </p>
          <p className="text-muted-foreground" data-testid="room-site-rules">
            {t('Website rules outside lessons:')}{' '}
            {data.outsideLessons
              ? <Link to={`/site-rules/${data.outsideLessons.id}`}>{data.outsideLessons.name}</Link>
              : t('none')}
            {' · '}{t('Time zone {zone}', { zone: data.timeZone })}
          </p>
          {data.lessons.length === 0 ? (
            <p className="text-muted-foreground">{t('No lessons. Add lessons to apply other website rules during them.')}</p>
          ) : (
            <Table>
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">{t('Day')}</TableHead>
                  <TableHead scope="col">{t('Time')}</TableHead>
                  <TableHead scope="col">{t('Website rules')}</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {data.lessons.map((l) => (
                  <TableRow key={l.id} aria-current={data.now.lesson === l.id ? 'true' : undefined}>
                    <TableCell>{t(WEEKDAYS[l.weekday] ?? '')}</TableCell>
                    <TableCell>{l.start}–{l.end}</TableCell>
                    <TableCell><Link to={`/site-rules/${l.ruleSet.id}`}>{l.ruleSet.name}</Link></TableCell>
                  </TableRow>
                ))}
              </TableBody>
          </Table>
          )}
        </>
      ) : null}
      {editing && data && (
        <TimetableDialog timetable={data} onClose={() => setEditing(false)} onDone={timetable.replace} />
      )}
    </Card>
  );
}

function TimetableDialog({ timetable, onClose, onDone }: {
  timetable: Timetable;
  onClose: () => void;
  onDone: (saved: Timetable) => void;
}) {
  const toast = useToast();
  const sets = useLoad((signal) => api.siteRules(signal), []);
  const published = (sets.data?.items ?? []).filter((s) => s.currentVersion !== null);
  // Each row has a local key, so removing a row keeps focus and half-typed times on the rows they belong to.
  const nextKey = useRef(0);
  const keyed = (lesson: NewLesson): Row => ({ ...lesson, key: nextKey.current++ });
  const [rows, setRows] = useState<Row[]>(() => timetable.lessons.map((l) => keyed({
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
    setRows([...rows, keyed({
      weekday: last?.weekday ?? 1, start, end: later(start, 45), ruleSetId: last?.ruleSetId ?? published[0]?.id ?? '',
    })]);
  }

  function copyMonday() {
    const monday = rows.filter((r) => r.weekday === 1);
    const others = rows.filter((r) => r.weekday === 6 || r.weekday === 7);
    setRows([...monday, ...[2, 3, 4, 5].flatMap((d) => monday.map((r) => keyed({ ...lesson(r), weekday: d }))),
      ...others]);
  }

  async function onSave() {
    setError(null);
    const missing = rows.findIndex((r) => !r.ruleSetId);
    if (missing >= 0) {
      setError(t('Lesson {n}: choose a rule set.', { n: missing + 1 }));
      return;
    }
    setBusy(true);
    try {
      const saved = await api.replaceTimetable(timetable.roomId, rows.map(lesson), timetable.revision);
      toast('success', t('Timetable saved.'));
      onDone(saved);
      onClose();
    } catch (failure) {
      setError(failure instanceof ApiError && failure.code === 'old_revision'
        ? t('Someone else changed this timetable. Close and open it again to see their change.')
        : lessonProblem(failure, rows) ?? describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Timetable of {name}', { name: timetable.roomName })} onClose={onClose} busy={busy}>
      <p className="text-muted-foreground">
        {t('Times are in {zone}. Lessons of one day may follow each other but not overlap.', { zone: timetable.timeZone })}
      </p>
      {sets.loading && !sets.data ? (
        <Loading label={t('Loading rule sets')} />
      ) : published.length === 0 ? (
        <p>{t('Publish a website rule set first; a lesson applies one.')}</p>
      ) : (
        <Table wrapClassName="shadow-none">
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Day')}</TableHead>
              <TableHead scope="col">{t('Start')}</TableHead>
              <TableHead scope="col">{tc('time', 'End')}</TableHead>
              <TableHead scope="col">{t('Website rules')}</TableHead>
              <TableHead scope="col"><span className="sr-only">{t('Remove')}</span></TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {rows.map((r, i) => (
              <TableRow key={r.key}>
                <TableCell>
                  <NativeSelect aria-label={t('Day of lesson {n}', { n: i + 1 })} value={r.weekday}
                    onChange={(e) => change(i, { weekday: Number(e.target.value) })}>
                    {[1, 2, 3, 4, 5, 6, 7].map((d) => <option key={d} value={d}>{t(WEEKDAYS[d] ?? '')}</option>)}
                  </NativeSelect>
                </TableCell>
                <TableCell>
                  <Input type="time" aria-label={t('Start of lesson {n}', { n: i + 1 })} value={r.start} required
                    onChange={(e) => change(i, { start: e.target.value })} />
                </TableCell>
                <TableCell>
                  <Input type="time" aria-label={t('End of lesson {n}', { n: i + 1 })} value={r.end} required
                    onChange={(e) => change(i, { end: e.target.value })} />
                </TableCell>
                <TableCell>
                  <NativeSelect aria-label={t('Rule set of lesson {n}', { n: i + 1 })} value={r.ruleSetId}
                    onChange={(e) => change(i, { ruleSetId: e.target.value })}>
                    <option value="">{t('Choose…')}</option>
                    {published.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
                  </NativeSelect>
                </TableCell>
                <TableCell>
                  <Button variant="outline" aria-label={t('Remove lesson {n}', { n: i + 1 })}
                    onClick={() => setRows(rows.filter((_, j) => j !== i))}>{t('Remove')}</Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      <PageActions>
        <Button variant="outline" onClick={add} disabled={busy || published.length === 0}>{t('Add lesson')}</Button>
        <Button variant="outline" onClick={copyMonday}
          disabled={busy || !rows.some((r) => r.weekday === 1)}>{t('Copy Monday to Tuesday–Friday')}</Button>
      </PageActions>
      {error && <FormError>{error}</FormError>}
      <div className="mt-6 flex flex-wrap justify-end gap-2">
        <Button variant="outline" onClick={onClose} disabled={busy} data-autofocus>{t('Cancel')}</Button>
        <Button onClick={onSave} disabled={busy}>
          {busy ? t('Saving…') : t('Save timetable')}
        </Button>
      </div>
    </Dialog>
  );
}
