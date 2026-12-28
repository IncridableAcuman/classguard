import { useEffect, useState, type FormEvent } from 'react';
import { ApiError, describeError } from '../api/client';
import {
  EVENT_LABEL, METHOD_LABEL, planLabel, som, subscriptionApi, type Invoice, type PaymentProvider, type SubscriptionEvent,
  type SubscriptionQuote, type SubscriptionStatus,
} from '../api/subscriptions';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { SubscriptionStatusCard } from '../components/SubscriptionStatusCard';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import * as navigate from '../lib/navigate';
import { L, language, t } from '../i18n';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

/** Like the server (D-219): 16 letters and digits (no 0, 1, I, O), case, dashes and spaces ignored. */
export function codeProblem(value: string): string | null {
  const v = value.toUpperCase().replace(/[\s-]/g, '');
  return /^[A-HJ-NP-Z2-9]{16}$/.test(v) ? null : t('Enter the 16 characters of the activation code as you received it.');
}

/**
 * Map 17.2 to 17.5, 17.8 (D-218 to D-221): the organization's own subscription. Every member sees the state; the
 * owner (organization.manage) enters an activation code and sees the history and the invoices.
 */
export function SubscriptionPage() {
  const { can } = useAuth();
  const owner = can('organization.manage');
  const status = useLoad((signal) => subscriptionApi.own(signal), []);
  const history = useLoad((signal) => (owner ? subscriptionApi.ownHistory(signal) : Promise.resolve(null)), [owner]);
  const providers = useLoad((signal) => (owner ? subscriptionApi.paymentProviders(signal) : Promise.resolve(null)),
    [owner]);

  return (
    <section aria-labelledby="subscription-title">
      <PageHeader>
        <div>
          <h1 id="subscription-title">{t('Subscription')}</h1>
          <p className="text-muted-foreground">
            {t('The plan of your organization, how many computers it allows and until when.')}
          </p>
        </div>
      </PageHeader>
      {status.loading && !status.data ? (
        <Loading label={t('Loading the subscription')} />
      ) : status.error ? (
        <ErrorState message={describeError(status.error)} onRetry={status.reload} />
      ) : status.data ? (
        <SubscriptionStatusCard status={status.data} />
      ) : null}
      {owner && status.data && (
        <OrderForm status={status.data} providers={providers.data?.providers ?? []}
          onOrdered={() => history.reload()} />
      )}
      {owner && <ActivationForm onActivated={() => { status.reload(); history.reload(); }} />}
      {owner && (history.loading && !history.data ? (
        <Loading label={t('Loading the history')} />
      ) : history.error ? (
        <ErrorState message={describeError(history.error)} onRetry={history.reload} />
      ) : history.data ? (
        <>
          <InvoiceTable invoices={history.data.invoices} providers={providers.data?.providers ?? []}
            onChanged={history.reload} />
          <EventTable events={history.data.events} />
        </>
      ) : null)}
      {!owner && (
        <p className="text-muted-foreground text-sm">
          {t('The owner of your organization pays the subscription.')}
        </p>
      )}
    </section>
  );
}

const MONTH_CHOICES = [1, 3, 6, 12];

/**
 * D-285: the owner orders computers for months at 5,000 UZS per computer and month; the server quotes the price
 * (also the rest of a running period for added computers), the order becomes an invoice paid online.
 */
function OrderForm({ status, providers, onOrdered }: {
  status: SubscriptionStatus; providers: PaymentProvider[]; onOrdered: () => void;
}) {
  const minimum = Math.max(1, status.devicesUsed);
  const [computers, setComputers] = useState(String(Math.max(minimum, status.trial ? 0 : status.deviceLimit ?? 0)));
  const [months, setMonths] = useState(1);
  const [quote, setQuote] = useState<SubscriptionQuote | null>(null);
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [ordered, setOrdered] = useState<Invoice | null>(null);
  const toast = useToast();
  const count = /^\d{1,6}$/.test(computers.trim()) ? Number(computers.trim()) : NaN;
  const countProblem = !Number.isInteger(count) || count < 1 || count > 100000
    ? t('Enter the number of computers (1 to 100,000).')
    : count < minimum
      ? t('{count} computers are enrolled now: order at least that many.', { count: minimum })
      : null;

  useEffect(() => {
    if (countProblem) {
      setQuote(null);
      return undefined;
    }
    const controller = new AbortController();
    const timer = window.setTimeout(() => {
      subscriptionApi.quote(count, months, controller.signal).then(setQuote, (failure) => {
        if (!controller.signal.aborted) setProblem(describeError(failure));
      });
    }, 250);
    return () => { window.clearTimeout(timer); controller.abort(); };
  }, [count, months, countProblem]);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setProblem(countProblem);
    if (countProblem) return;
    setBusy(true);
    try {
      const invoice = await subscriptionApi.order(count, months);
      setOrdered(invoice);
      toast('success', t('Invoice {number} created.', { number: invoice.number }));
      onOrdered();
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.code === 'too_many_open_invoices'
        ? t('There are already 5 unpaid invoices. Pay or cancel one of them below.')
        : describeError(failure));
    }
    setBusy(false);
  }

  return (
    <Card as="form" className="mb-5 grid gap-3" onSubmit={onSubmit} noValidate aria-labelledby="order-title">
      <h2 id="order-title" className="mb-0">{t('Pay the subscription')}</h2>
      <p className="text-muted-foreground text-sm">
        {t('{price} per computer for one month (30 days). Choose how many computers and how many months.',
          { price: som(5000) })}
      </p>
      <div className="flex flex-wrap items-end gap-4 [&>label]:mb-0">
        <Field className="w-44">
          <span>{t('Computers')}</span>
          <Input name="computers" inputMode="numeric" value={computers} aria-invalid={!!countProblem}
            onChange={(e) => { setComputers(e.target.value); setOrdered(null); setProblem(null); }} />
        </Field>
        <fieldset className="grid gap-1">
          <legend className="mb-1 text-sm font-medium">{t('Months')}</legend>
          <div className="flex gap-1" role="group">
            {MONTH_CHOICES.map((m) => (
              <Button key={m} type="button" size="sm" variant={months === m ? 'default' : 'outline'}
                aria-pressed={months === m} onClick={() => { setMonths(m); setOrdered(null); }}>
                {t('{count} mo.', { count: m })}
              </Button>
            ))}
          </div>
        </fieldset>
      </div>
      <p className="text-muted-foreground text-xs">
        {t('{count} computers are enrolled now.', { count: status.devicesUsed })}
      </p>
      {countProblem ? (
        <p className="text-destructive text-sm" role="alert">{countProblem}</p>
      ) : quote && (
        <div className="bg-muted/40 rounded-md p-3 text-sm" data-testid="order-quote" aria-live="polite">
          <div>
            {t('{computers} computers × {months} months × {price}', {
              computers: quote.computers, months: quote.months, price: som(quote.pricePerComputerMonthUzs),
            })} = {som(quote.monthsUzs)}
          </div>
          {quote.addedUzs > 0 && (
            <div>
              {t('Added computers for the remaining {days} days of the current period', { days: quote.addedDays })}
              {' '}= {som(quote.addedUzs)}
            </div>
          )}
          <div className="mt-1 text-base font-semibold">{t('Total: {amount}', { amount: som(quote.amountUzs) })}</div>
          <div className="text-muted-foreground text-xs">
            {t('Paid until {end} (from {start}).', { start: dateTime(quote.startsAt), end: dateTime(quote.endsAt) })}
          </div>
        </div>
      )}
      {problem && !countProblem && <FormError>{problem}</FormError>}
      {ordered ? (
        <div className="grid gap-1 text-sm">
          <p>{t('Invoice {number} for {amount} is ready.', { number: ordered.number, amount: som(ordered.amountUzs) })}</p>
          {providers.length > 0 ? (
            <PayButtons invoice={ordered} providers={providers} />
          ) : (
            <p className="text-muted-foreground">
              {t('Online payment is not set up on this server yet: send the invoice number to ClassGuard to pay by bank transfer.')}
            </p>
          )}
        </div>
      ) : (
        <div>
          <Button type="submit" disabled={busy || !!countProblem || !quote}>
            {busy ? t('Creating…') : t('Create the invoice')}
          </Button>
        </div>
      )}
    </Card>
  );
}

function ActivationForm({ onActivated }: { onActivated: () => void }) {
  const [code, setCode] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = codeProblem(code);
    setProblem(issue);
    if (issue) return;
    setBusy(true);
    try {
      const done = await subscriptionApi.activate(code.trim());
      setCode('');
      toast('success', t('Activated: {plan}.', { plan: done.activatedPlan }));
      onActivated();
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.code === 'code_refused'
        ? t('This activation code is not valid: it may be mistyped, used, cancelled, expired or for another organization.')
        : failure instanceof ApiError && failure.code === 'too_many_requests'
          ? t('Too many tries. Try again in an hour.')
          : describeError(failure));
    }
    setBusy(false);
  }

  return (
    <Card as="form" className="mb-5 grid gap-3" onSubmit={onSubmit} noValidate aria-label={t('Enter an activation code')}>
      <h2 className="mb-0">{t('Enter an activation code')}</h2>
      <p className="text-muted-foreground text-sm">
        {t('ClassGuard gives you a code after the payment. It applies the plan at once; before the end of the same plan it extends from the end.')}
      </p>
      <div className="flex flex-wrap items-end gap-3 [&>label]:mb-0">
        <Field className="min-w-72 flex-1">
          <span>{t('Activation code')}</span>
          <Input name="activation-code" autoComplete="off" spellCheck={false} maxLength={64} className="font-mono"
            value={code} onChange={(e) => setCode(e.target.value)} placeholder="XXXX-XXXX-XXXX-XXXX" />
        </Field>
        <Button type="submit" disabled={busy}>{busy ? t('Activating…') : t('Activate')}</Button>
      </div>
      {problem && <FormError>{problem}</FormError>}
    </Card>
  );
}

const INVOICE_LABEL = { issued: L('Waiting for payment'), paid: L('Paid'), cancelled: L('Cancelled') };
const INVOICE_TONE = { issued: 'warning', paid: 'success', cancelled: 'neutral' } as const;

export function invoiceState(i: Invoice) {
  return <Badge variant={INVOICE_TONE[i.state]}>{t(INVOICE_LABEL[i.state])}</Badge>;
}

/** Map 17.7 (D-245): opens the provider's payment page for an issued invoice; the provider confirms to ClassGuard. */
function PayButtons({ invoice, providers }: { invoice: Invoice; providers: PaymentProvider[] }) {
  const [busy, setBusy] = useState<PaymentProvider | null>(null);
  const toast = useToast();

  async function pay(provider: PaymentProvider) {
    setBusy(provider);
    try {
      const { url } = await subscriptionApi.paymentLink(invoice.id, provider, language());
      navigate.openExternal(url);
    } catch (failure) {
      toast('error', failure instanceof ApiError && failure.code === 'invoice_not_open'
        ? t('This invoice is already paid or cancelled. Reload the page.')
        : describeError(failure));
      setBusy(null);
    }
  }

  return (
    <div className="mt-1 flex flex-wrap gap-2">
      {providers.map((p) => (
        <Button key={p} size="sm" variant="outline" disabled={busy !== null} onClick={() => pay(p)}
          aria-label={t('Pay invoice {number} with {provider}', { number: invoice.number, provider: METHOD_LABEL[p] })}>
          {busy === p ? t('Opening…') : t('Pay with {provider}', { provider: METHOD_LABEL[p] })}
        </Button>
      ))}
    </div>
  );
}

/** D-285: an own per-computer invoice that is not paid yet may be cancelled by the owner. */
function CancelOrder({ invoice, onChanged }: { invoice: Invoice; onChanged: () => void }) {
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  async function cancel() {
    setBusy(true);
    try {
      await subscriptionApi.cancelOrder(invoice.id);
      toast('success', t('Invoice {number} cancelled.', { number: invoice.number }));
      onChanged();
    } catch (failure) {
      toast('error', describeError(failure));
      setBusy(false);
    }
  }
  return (
    <Button size="sm" variant="ghost" disabled={busy} onClick={cancel}
      aria-label={t('Cancel invoice {number}', { number: invoice.number })}>
      {busy ? t('Cancelling…') : t('Cancel')}
    </Button>
  );
}

export function invoiceWhat(i: Invoice) {
  return i.perComputer
    ? t('{computers} computers × {months} months', { computers: i.deviceLimit, months: i.periods })
    : `${i.planName} × ${i.periods}`;
}

function InvoiceTable({ invoices, providers, onChanged }: {
  invoices: Invoice[]; providers: PaymentProvider[]; onChanged: () => void;
}) {
  const payable = providers.length > 0 && invoices.some((i) => i.state === 'issued' && i.amountUzs > 0);
  return (
    <Card as="section" className="mb-5" aria-labelledby="invoices-title">
      <h2 id="invoices-title">{t('Invoices')}</h2>
      {payable && (
        <p className="text-muted-foreground text-sm">
          {t('Pay an open invoice online: the subscription applies as soon as the payment is confirmed. Card details are entered on the payment service, never in ClassGuard.')}
        </p>
      )}
      {invoices.length === 0 ? (
        <p className="text-muted-foreground text-sm">{t('No invoices yet.')}</p>
      ) : (
        <Table aria-label={t('Invoices')}>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Number')}</TableHead>
              <TableHead scope="col">{t('Issued')}</TableHead>
              <TableHead scope="col">{t('Plan')}</TableHead>
              <TableHead scope="col" className="text-right">{t('Amount')}</TableHead>
              <TableHead scope="col">{t('State')}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {invoices.map((i) => (
              <TableRow key={i.id}>
                <TableCell className="font-mono text-sm">{i.number}</TableCell>
                <TableCell className="text-sm">{dateTime(i.issuedAt)}</TableCell>
                <TableCell className="text-sm">{invoiceWhat(i)}</TableCell>
                <TableCell className="text-right text-sm">{som(i.amountUzs)}</TableCell>
                <TableCell>
                  {invoiceState(i)}
                  {i.paidAt && (
                    <div className="text-muted-foreground text-xs">
                      {dateTime(i.paidAt)}{i.paymentMethod ? ` · ${t(METHOD_LABEL[i.paymentMethod])}` : ''}
                    </div>
                  )}
                  {i.state === 'issued' && i.amountUzs > 0 && providers.length > 0 && (
                    <PayButtons invoice={i} providers={providers} />
                  )}
                  {i.state === 'issued' && i.perComputer && <CancelOrder invoice={i} onChanged={onChanged} />}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
    </Card>
  );
}

export function EventTable({ events }: { events: SubscriptionEvent[] }) {
  return (
    <Card as="section" className="mb-5" aria-labelledby="history-title">
      <h2 id="history-title">{t('Subscription history')}</h2>
      {events.length === 0 ? (
        <EmptyState title={t('No changes yet')}>{t('Plans, codes and payments appear here.')}</EmptyState>
      ) : (
        <Table aria-label={t('Subscription history')}>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('When')}</TableHead>
              <TableHead scope="col">{t('What')}</TableHead>
              <TableHead scope="col">{t('Plan')}</TableHead>
              <TableHead scope="col">{t('By')}</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {events.map((e) => (
              <TableRow key={e.id}>
                <TableCell className="text-sm">{dateTime(e.occurredAt)}</TableCell>
                <TableCell className="text-sm">
                  {t(EVENT_LABEL[e.kind] ?? e.kind)}
                  {e.amountUzs != null && <span className="text-muted-foreground"> · {som(e.amountUzs)}</span>}
                  {e.note && <div className="text-muted-foreground text-xs">{e.note}</div>}
                </TableCell>
                <TableCell className="text-sm">
                  {planLabel(e.planName)}
                  {e.endsAt && <div className="text-muted-foreground text-xs">{t('until {time}', { time: dateTime(e.endsAt) })}</div>}
                </TableCell>
                <TableCell className="text-sm">{e.actorName}</TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
    </Card>
  );
}
