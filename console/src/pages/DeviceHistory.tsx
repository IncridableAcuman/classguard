import { useEffect, useState } from 'react';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import type { DeviceEvent } from '../api/types';
import { dateTime, eventTypeLabel } from '../format';
import { EmptyState, ErrorState, Loading } from '../components/States';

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
    <section className="card section" aria-labelledby="history-title">
      <div className="card-head">
        <h2 id="history-title">History</h2>
        <label className="inline-field">
          <span className="sr-only">Event type</span>
          <select aria-label="Event type" value={type} onChange={(e) => setType(e.target.value)}>
            {TYPES.map((t) => (
              <option key={t} value={t}>{t ? eventTypeLabel(t) : 'All events'}</option>
            ))}
          </select>
        </label>
      </div>
      {error ? (
        <ErrorState message={describeError(error)} onRetry={() => setAttempt((n) => n + 1)} />
      ) : loading && items.length === 0 ? (
        <Loading label="Loading history" />
      ) : items.length === 0 ? (
        <EmptyState title="No history entries" />
      ) : (
        <>
          <ol className="timeline">
            {items.map((e) => (
              <li key={e.id}>
                <time dateTime={e.time}>{dateTime(e.time)}</time>
                <span className="badge">{eventTypeLabel(e.type)}</span>
                <span>{e.summary}</span>
              </li>
            ))}
          </ol>
          {next && (
            <button type="button" className="button" onClick={more} disabled={loading}>
              {loading ? 'Loading…' : 'Show more'}
            </button>
          )}
        </>
      )}
    </section>
  );
}
