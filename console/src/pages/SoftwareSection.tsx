import { useMemo, useState } from 'react';
import { api } from '../api/endpoints';
import { describeError } from '../api/client';
import { useLoad } from '../components/useLoad';
import { ErrorState, Loading } from '../components/States';
import { dateTime } from '../format';
import { Badge } from '../components/ui/badge';
import { Card } from '../components/ui/card';
import { Input } from '../components/ui/input';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

/** Rows shown at once; the search narrows a longer list. */
const SHOWN = 300;

/**
 * Installed software of a device (FR-INV-001 AC-07.2, application map 9.1) as the agent reported it from the
 * system's program list. Names come from the device and may be false: React renders them as plain text only.
 * Installs, removals and version changes appear in the device history.
 */
export function SoftwareSection({ deviceId }: { deviceId: string }) {
  const load = useLoad((signal) => api.deviceSoftware(deviceId, signal), [deviceId]);
  const patterns = useLoad((signal) => api.unwantedSoftware(signal).catch(() => ({ items: [] })), []);
  const [search, setSearch] = useState('');
  const software = load.data?.software;
  const found = useMemo(() => {
    const term = search.trim().toLowerCase();
    const items = software?.items ?? [];
    return term ? items.filter((p) => p.name.toLowerCase().includes(term)) : items;
  }, [software, search]);
  const unwanted = useMemo(() => {
    const list = (patterns.data?.items ?? []).map((p) => p.pattern.toLowerCase());
    return (name: string) => list.some((p) => name.toLowerCase().includes(p));
  }, [patterns.data]);
  const unwantedCount = (software?.items ?? []).filter((p) => unwanted(p.name)).length;

  return (
    <Card as="section" aria-labelledby="software-title" className="mt-5">
      <h2 id="software-title">Installed software</h2>
      {load.loading && !load.data ? (
        <Loading label="Loading installed software" />
      ) : load.error ? (
        <ErrorState message={describeError(load.error)} onRetry={load.reload} />
      ) : !software ? (
        <p className="text-muted-foreground" data-testid="software-none">
          Not reported yet. The agent sends the program list with its inventory after it starts and every 24 hours.
        </p>
      ) : (
        <>
          <div className="flex flex-wrap items-end gap-3">
            <label className="flex flex-col gap-1.5 text-sm font-medium">
              Search programs
              <Input className="w-64" value={search} onChange={(e) => setSearch(e.target.value)} maxLength={100} />
            </label>
            <p className="text-muted-foreground text-sm" data-testid="software-count">
              {search.trim() ? `${found.length} of ${software.total} programs` : `${software.total} programs`} ·
              collected {dateTime(software.collectedAt)} (computer clock)
            </p>
            {unwantedCount > 0 && (
              <Badge variant="warning" data-testid="software-unwanted">
                {unwantedCount} on the unwanted list
              </Badge>
            )}
          </div>
          {found.length === 0 ? (
            <p className="text-muted-foreground">No program matches.</p>
          ) : (
            <Table wrapClassName="mt-3">
              <TableHeader>
                <TableRow>
                  <TableHead scope="col">Program</TableHead>
                  <TableHead scope="col">Version</TableHead>
                  <TableHead scope="col">Publisher</TableHead>
                </TableRow>
              </TableHeader>
              <TableBody>
                {found.slice(0, SHOWN).map((p) => (
                  <TableRow key={`${p.name}\u0000${p.version ?? ''}`}>
                    <TableCell>
                      {p.name}
                      {unwanted(p.name) && <Badge variant="warning" className="ml-2">Unwanted</Badge>}
                    </TableCell>
                    <TableCell>{p.version ?? '—'}</TableCell>
                    <TableCell>{p.publisher ?? '—'}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
          {found.length > SHOWN && (
            <p className="text-muted-foreground text-sm">
              The first {SHOWN} of {found.length} are shown; search to find others.
            </p>
          )}
        </>
      )}
    </Card>
  );
}
