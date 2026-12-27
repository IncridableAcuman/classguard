import { useState } from 'react';
import { ApiError, describeError } from '../api/client';
import { inquiriesApi, type Inquiry, type InquiryState } from '../api/inquiries';
import { useLoad } from '../components/useLoad';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { Pager } from '../components/Pager';
import { useToast } from '../components/Toasts';
import { L, locale, t } from '../i18n';
import { Badge } from '../components/ui/badge';
import { Card } from '../components/ui/card';
import { NativeSelect } from '../components/ui/native-select';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

const STATES: { value: InquiryState; label: string }[] = [
  { value: 'new', label: L('New') },
  { value: 'contacted', label: L('Contacted') },
  { value: 'closed', label: L('Closed') },
];
const LANGUAGE: Record<Inquiry['language'], string> = { uz: L('Uzbek'), ru: L('Russian'), en: L('English') };

function stateLabel(state: InquiryState): string {
  const label = STATES.find((s) => s.value === state)?.label;
  return label ? t(label) : state;
}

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
          <h1 id="inquiries-title">{t('Inquiries')}</h1>
          <p className="text-muted-foreground">
            {t('Requests sent with the contact form of the landing page.')}
            {list.data ? ` ${t('{count} new.', { count: list.data.open })}` : ''}
          </p>
        </div>
        <label className="flex items-center gap-2 text-sm">
          <span>{t('Show')}</span>
          <NativeSelect
            aria-label={t('Show inquiries')}
            value={filter}
            onChange={(e) => { setFilter(e.target.value as InquiryState | ''); setCursors([undefined]); }}
          >
            <option value="">{t('All')}</option>
            {STATES.map((s) => <option key={s.value} value={s.value}>{t(s.label)}</option>)}
          </NativeSelect>
        </label>
      </PageHeader>
      {list.loading && !list.data ? (
        <Loading label={t('Loading inquiries')} />
      ) : list.error ? (
        <ErrorState message={describeError(list.error)} onRetry={list.reload} />
      ) : items.length === 0 ? (
        <EmptyState title={t('No inquiries')}>{t('Inquiries sent from the landing page appear here.')}</EmptyState>
      ) : (
        <Card>
          <Table data-testid="inquiries">
            <TableHeader>
              <TableRow>
                <TableHead scope="col">{t('Received')}</TableHead>
                <TableHead scope="col">{t('Contact')}</TableHead>
                <TableHead scope="col">{t('Organization')}</TableHead>
                <TableHead scope="col">{t('Message')}</TableHead>
                <TableHead scope="col">{t('State')}</TableHead>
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
      toast('success', `${inquiry.name}: ${stateLabel(state)}.`);
    } catch (failure) {
      toast('error', failure instanceof ApiError && failure.code === 'revision_conflict'
        ? t('Someone else changed this inquiry. The list is reloaded.')
        : describeError(failure));
    } finally {
      setBusy(false);
      onChanged();
    }
  }

  return (
    <TableRow>
      <TableCell className="whitespace-nowrap align-top">
        {new Date(inquiry.createdAt).toLocaleString(locale(), { dateStyle: 'medium', timeStyle: 'short' })}
        <div className="text-xs text-muted-foreground">{LANGUAGE[inquiry.language] ? t(LANGUAGE[inquiry.language]) : inquiry.language}</div>
      </TableCell>
      <TableCell className="align-top">
        <div className="font-medium">{inquiry.name}</div>
        <a className="text-sm underline-offset-2 hover:underline" href={`tel:${inquiry.phone.replace(/[^\d+]/g, '')}`}>
          {inquiry.phone}
        </a>
      </TableCell>
      <TableCell className="align-top">
        {inquiry.organization ?? <span className="text-muted-foreground">—</span>}
        {inquiry.computers != null && <div className="text-xs text-muted-foreground">{t('{count} computers', { count: inquiry.computers })}</div>}
      </TableCell>
      <TableCell className="max-w-md align-top whitespace-pre-line">
        {inquiry.message ?? <span className="text-muted-foreground">—</span>}
      </TableCell>
      <TableCell className="align-top">
        <div className="flex flex-col items-start gap-2">
          <Badge variant={inquiry.state === 'new' ? 'warning' : inquiry.state === 'contacted' ? 'info' : 'success'}>
            {stateLabel(inquiry.state)}
          </Badge>
          <NativeSelect
            aria-label={t('State of the inquiry of {name}', { name: inquiry.name })}
            value={inquiry.state}
            disabled={busy}
            onChange={(e) => change(e.target.value as InquiryState)}
          >
            {STATES.map((s) => <option key={s.value} value={s.value}>{t(s.label)}</option>)}
          </NativeSelect>
          {inquiry.changedByName && (
            <span className="text-xs text-muted-foreground">{t('by {name}', { name: inquiry.changedByName })}</span>
          )}
        </div>
      </TableCell>
    </TableRow>
  );
}
