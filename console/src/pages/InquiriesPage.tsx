import { useState } from 'react';
import { ApiError, describeError } from '../api/client';
import { inquiriesApi, type Inquiry, type InquiryState } from '../api/inquiries';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { Badge } from '../components/ui/badge';
import { Card } from '../components/ui/card';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

const STATES: { value: InquiryState; label: string }[] = [
  { value: 'new', label: 'New' },
  { value: 'contacted', label: 'Contacted' },
  { value: 'closed', label: 'Closed' },
];
const LANGUAGE: Record<Inquiry['language'], string> = { uz: 'Uzbek', ru: 'Russian', en: 'English' };
const when = new Intl.DateTimeFormat('en-GB', { dateStyle: 'medium', timeStyle: 'short' });

/**
 * Inquiries from the contact form of the landing page, for the Platform Operator (org.manage): newest first, filtered
 * by state, each moved through New, Contacted and Closed. Every change is in the platform audit log.
 */
export function InquiriesPage() {
  const [filter, setFilter] = useState<InquiryState | ''>('');
  const [cursors, setCursors] = useState<(string | undefined)[]>([undefined]);
  const cursor = cursors[cursors.length - 1];
  const list = useLoad((signal) => inquiriesApi.list(filter || undefined, cursor, signal), [filter, cursor]);
  const items = list.data?.items ?? [];

  return (
    <section aria-labelledby="inquiries-title">
      <PageHeader>
        <div>
          <h1 id="inquiries-title">Inquiries</h1>
          <p className="text-muted-foreground">
            Requests sent with the contact form of the landing page.
            {list.data ? ` ${list.data.open} new.` : ''}
          </p>
        </div>
        <label className="flex items-center gap-2 text-sm">
          <span>Show</span>
          <NativeSelect
            aria-label="Show inquiries"
            value={filter}
            onChange={(e) => { setFilter(e.target.value as InquiryState | ''); setCursors([undefined]); }}
          >
            <option value="">All</option>
            {STATES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
          </NativeSelect>
        </label>
      </PageHeader>
      {list.loading && !list.data ? (
        <Loading label="Loading inquiries" />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : items.length === 0 ? (
        <EmptyState title="No inquiries">Inquiries sent from the landing page appear here.</EmptyState>
      ) : (
        <Card>
          <Table data-testid="inquiries">
            <TableHeader>
              <TableRow>
                <TableHead scope="col">Received</TableHead>
                <TableHead scope="col">Contact</TableHead>
                <TableHead scope="col">Organization</TableHead>
                <TableHead scope="col">Message</TableHead>
                <TableHead scope="col">State</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {items.map((i) => <InquiryRow key={i.id} inquiry={i} onChanged={list.reload} />)}
            </TableBody>
          </Table>
          <Pager
            page={cursors.length}
            hasPrevious={cursors.length > 1}
            hasNext={!!list.data?.nextCursor}
            onPrevious={() => setCursors((c) => c.slice(0, -1))}
            onNext={() => setCursors((c) => [...c, list.data?.nextCursor ?? undefined])}
          />
        </Card>
      )}
    </section>
  );
}

function InquiryRow({ inquiry, onChanged }: { inquiry: Inquiry; onChanged: () => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);

  async function change(state: InquiryState) {
    setBusy(true);
    try {
      await inquiriesApi.change(inquiry.id, state, inquiry.revision);
      toast('success', `${inquiry.name}: ${STATES.find((s) => s.value === state)?.label}.`);
    } catch (failure) {
      toast('error', failure instanceof ApiError && failure.code === 'revision_conflict'
        ? 'Someone else changed this inquiry. The list is reloaded.'
        : describeError(failure));
    } finally {
      setBusy(false);
      onChanged();
    }
  }

  return (
    <TableRow>
      <TableCell className="whitespace-nowrap align-top">
        {when.format(new Date(inquiry.createdAt))}
        <div className="text-xs text-muted-foreground">{LANGUAGE[inquiry.language]}</div>
      </TableCell>
      <TableCell className="align-top">
        <div className="font-medium">{inquiry.name}</div>
        <a className="text-sm underline-offset-2 hover:underline" href={`tel:${inquiry.phone.replace(/[^\d+]/g, '')}`}>
          {inquiry.phone}
        </a>
      </TableCell>
      <TableCell className="align-top">
        {inquiry.organization ?? <span className="text-muted-foreground">—</span>}
        {inquiry.computers != null && <div className="text-xs text-muted-foreground">{inquiry.computers} computers</div>}
      </TableCell>
      <TableCell className="max-w-md align-top whitespace-pre-line">
        {inquiry.message ?? <span className="text-muted-foreground">—</span>}
      </TableCell>
      <TableCell className="align-top">
        <div className="flex flex-col items-start gap-2">
          <Badge variant={inquiry.state === 'new' ? 'warning' : inquiry.state === 'contacted' ? 'info' : 'success'}>
            {STATES.find((s) => s.value === inquiry.state)?.label}
          </Badge>
          <NativeSelect
            aria-label={`State of the inquiry of ${inquiry.name}`}
            value={inquiry.state}
            disabled={busy}
            onChange={(e) => change(e.target.value as InquiryState)}
          >
            {STATES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
          </NativeSelect>
          {inquiry.changedByName && (
            <span className="text-xs text-muted-foreground">by {inquiry.changedByName}</span>
          )}
        </div>
      </TableCell>
    </TableRow>
  );
}
