import { useEffect, useState } from 'react';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { DeviceEvent } from '../api/types';
import { dateTime, eventTypeLabel } from '../format';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card, CardHeader } from '../components/ui/card';
import { NativeSelect } from '../components/ui/native-select';
import { t } from '../i18n';

const TYPES = ['', 'revoked', 'retirement_requested', 'retired', 'ownership_changed'];

/** Device history, newest first (FR-ADM-002/1, GET /api/v1/devices/{id}/events), with "Show more". */
export function DeviceHistory({ deviceId, version }: { deviceId: string; version: number }) {
  const [type, setType] = useState('');
  const [items, setItems] = useState<DeviceEvent[]>([]);
  const [next, setNext] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    api
      .deviceEvents(deviceId, { type: type || undefined, limit: 20 }, controller.signal)
      .then((page) => {
        setItems(page.items);
        setNext(page.nextCursor);
        setLoading(false);
      })
      .catch((e: unknown) => {
        if (!controller.signal.aborted) {
          setError(e);
          setLoading(false);
        }
      });
    return () => controller.abort();
  }, [deviceId, type, version, attempt]);

  async function more() {
    if (!next) return;
    setLoading(true);
    try {
      const page = await api.deviceEvents(deviceId, { type: type || undefined, cursor: next, limit: 20 });
      setItems((all) => [...all, ...page.items]);
      setNext(page.nextCursor);
    } catch (e) {
      setError(e);
    } finally {
      setLoading(false);
    }
  }

  return (
    <Card as="section" className="mt-5" aria-labelledby="history-title">
      <CardHeader>
        <h2 id="history-title">{t('History')}</h2>
        <label className="inline-flex">
          <span className="sr-only">{t('Event type')}</span>
          <NativeSelect aria-label={t('Event type')} value={type} onChange={(e) => setType(e.target.value)}>
            {TYPES.map((type) => (
              <option key={type} value={type}>{type ? eventTypeLabel(type) : t('All events')}</option>
            ))}
          </NativeSelect>
        </label>
      </CardHeader>
      {error ? (
        <ErrorState message={describeError(error)} onRetry={() => setAttempt((n) => n + 1)} />
      ) : loading && items.length === 0 ? (
        <Loading label={t('Loading history')} />
      ) : items.length === 0 ? (
        <EmptyState title={t('No history entries')} />
      ) : (
        <>
          <ol className="relative m-0 mb-3 list-none p-0 before:absolute before:top-2 before:bottom-2 before:left-[5px] before:w-px before:bg-border">
            {items.map((e) => (
              <li
                key={e.id}
                className="relative grid grid-cols-1 items-center gap-1 py-2.5 pl-6 text-sm sm:grid-cols-[190px_auto_1fr] sm:gap-3"
              >
                <span
                  aria-hidden="true"
                  className="absolute top-1/2 left-0 size-[11px] -translate-y-1/2 rounded-full border-2 border-card bg-primary/70 ring-1 ring-border"
                />
                <time className="text-xs text-muted-foreground tabular-nums" dateTime={e.time}>{dateTime(e.time)}</time>
                <Badge>{eventTypeLabel(e.type)}</Badge>
                <span>{e.summary}</span>
              </li>
            ))}
          </ol>
          {next && (
            <Button variant="outline" onClick={more} disabled={loading}>
              {loading ? t('Loading…') : t('Show more')}
            </Button>
          )}
        </>
      )}
    </Card>
  );
}
