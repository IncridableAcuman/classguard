import { useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router';
import { ApiError, describeError } from '../api/client';
import {
  METHOD_LABEL, period, som, subscriptionApi, type ActivationCode, type Invoice, type PaymentMethod,
  type SubscriptionDetail, type SubscriptionPlan,
} from '../api/subscriptions';
import { Dialog } from '../components/Dialog';
import { ErrorState, Loading } from '../components/States';
import { SubscriptionStatusCard } from '../components/SubscriptionStatusCard';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { L, t } from '../i18n';
import { Alert, FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';
import { Textarea } from '../components/ui/textarea';
import { EventTable, invoiceState, invoiceWhat } from './SubscriptionPage';
import { whole } from './SubscriptionsPage';

type Action = 'apply' | 'code' | 'invoice';

/** Map 17.2, 17.4, 17.6 to 17.8 (D-219, D-221): the Platform Operator's view of one organization's subscription. */
export function SubscriptionDetailPage() {
  const { id = '' } = useParams();
  const detail = useLoad((signal) => subscriptionApi.detail(id, signal), [id]);
  const plans = useLoad((signal) => subscriptionApi.plans(signal), []);
  const [shown, setShown] = useState<SubscriptionDetail | null>(null);
  const [code, setCode] = useState<string | null>(null);
  const d = shown?.organizationId === id ? shown : detail.data;
  const offered = (plans.data?.items ?? []).filter((p) => !p.archived);

  function changed(next: SubscriptionDetail) {
    setShown(next);
  }

  return (
    <section aria-labelledby="subscription-detail-title">
      <PageHeader>
        <div>
          <p className="text-sm"><Link to="/subscriptions">{t('Subscriptions')}</Link></p>
          <h1 id="subscription-detail-title">{d?.name ?? t('Subscription')}</h1>
          {d && <p className="text-muted-foreground">{d.signInName}</p>}
        </div>
      </PageHeader>
      {detail.loading && !d ? (
        <Loading label={t('Loading the subscription')} />
      ) : detail.error && !d ? (
        <ErrorState message={describeError(detail.error)} onRetry={detail.reload} />
      ) : d ? (
        <>
          <SubscriptionStatusCard status={d.subscription} />
          {code && (
            <Card as="section" className="mb-5 border-warning/40 ring-4 ring-warning/10" aria-labelledby="code-title">
              <h2 id="code-title">{t('Activation code')}</h2>
              <Alert as="p" variant="warning" role="alert">
                {t('Give this code to the owner of the organization. It is shown only this once and is valid for 30 days.')}
              </Alert>
              <code className="my-3 block w-fit rounded-md border bg-card px-3 py-2 font-mono text-lg select-all"
                aria-label={t('Activation code value')}>{code}</code>
              <Button onClick={() => setCode(null)}>{t('I have passed it on; hide')}</Button>
            </Card>
          )}
          <ActionsCard organizationId={id} plans={offered} onChanged={changed} onCode={setCode} />
          <InvoicesCard organizationId={id} invoices={d.invoices} onChanged={changed} />
          <CodesCard organizationId={id} codes={d.codes} onChanged={changed} />
          <EventTable events={d.events} />
        </>
      ) : null}
    </section>
  );
}

const ACTIONS: { key: Action; label: string }[] = [
  { key: 'apply', label: L('Apply a plan now') },
  { key: 'code', label: L('Issue an activation code') },
  { key: 'invoice', label: L('Issue an invoice') },
];

function ActionsCard({ organizationId, plans, onChanged, onCode }: {
  organizationId: string; plans: SubscriptionPlan[]; onChanged: (d: SubscriptionDetail) => void;
  onCode: (code: string) => void;
}) {
  const [action, setAction] = useState<Action>('invoice');
  const [planId, setPlanId] = useState('');
  const [periods, setPeriods] = useState('1');
  const [amount, setAmount] = useState('');
  const [note, setNote] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();
  const plan = plans.find((p) => p.id === planId);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = !plan ? t('Choose a plan.')
      : !whole(periods, 1, 5) ? t('Choose 1 to 5 periods.')
        : action === 'invoice' && amount.trim() && !whole(amount, 0, 500_000_000_000) ? t('Enter the amount in som, 0 or more.')
          : null;
    setProblem(issue);
    if (issue || !plan) return;
    setBusy(true);
    try {
      const count = Number(periods);
      if (action === 'apply') {
        onChanged(await subscriptionApi.applyPlan(organizationId, plan.id, count, note.trim()));
        toast('success', t('Plan applied.'));
      } else if (action === 'code') {
        const issued = await subscriptionApi.issueCode(organizationId, plan.id, count);
        onChanged(issued.subscription);
        onCode(issued.code);
      } else {
        onChanged(await subscriptionApi.issueInvoice(organizationId, plan.id, count, amount.trim() ? Number(amount) : null));
        toast('success', t('Invoice issued.'));
      }
      setNote('');
      setAmount('');
    } catch (failure) {
      setProblem(failure instanceof ApiError && failure.code === 'plan_archived'
        ? t('This plan is archived. Choose another plan.') : describeError(failure));
    }
    setBusy(false);
  }

  return (
    <Card as="form" className="mb-5 grid gap-3" onSubmit={onSubmit} noValidate aria-label={t('Change the subscription')}>
      <h2 className="mb-0">{t('Change the subscription')}</h2>
      <div role="radiogroup" aria-label={t('Way')} className="flex flex-wrap gap-2">
        {ACTIONS.map((a) => (
          <Button key={a.key} type="button" size="sm" variant={action === a.key ? 'default' : 'outline'}
            role="radio" aria-checked={action === a.key} onClick={() => { setAction(a.key); setProblem(null); }}>
            {t(a.label)}
          </Button>
        ))}
      </div>
      <p className="text-muted-foreground text-sm">
        {action === 'apply' ? t('The plan applies at once, for example after a payment outside ClassGuard. Before the end of the same plan it extends from the end, otherwise from now.')
          : action === 'code' ? t('The owner enters the code on the Subscription page; then the plan applies. Valid 30 days, shown once.')
            : t('The invoice waits for payment. When you record the payment, its plan applies.')}
      </p>
      <div className="flex flex-wrap items-end gap-3 [&>label]:mb-0">
        <Field className="min-w-56">
          <span>{t('Plan')}</span>
          <select name="plan" className="h-9 rounded-md border bg-background px-2 text-sm" value={planId}
            onChange={(e) => setPlanId(e.target.value)}>
            <option value="">{t('Choose…')}</option>
            {plans.map((p) => (
              <option key={p.id} value={p.id}>
                {t('{name}: {devices} computers, {period}, {price}', {
                  name: p.name, devices: p.deviceLimit, period: period(p.periodDays), price: som(p.priceUzs),
                })}
              </option>
            ))}
          </select>
        </Field>
        <Field>
          <span>{t('Periods')}</span>
          <Input name="periods" inputMode="numeric" className="w-20" value={periods} onChange={(e) => setPeriods(e.target.value)} />
        </Field>
        {action === 'invoice' && (
          <Field>
            <span>{t('Amount (UZS)')}</span>
            <Input name="amount" inputMode="numeric" className="w-40" value={amount} onChange={(e) => setAmount(e.target.value)}
              placeholder={plan && whole(periods, 1, 5) ? String(plan.priceUzs * Number(periods)) : ''} />
          </Field>
        )}
      </div>
      {action === 'apply' && (
        <Field>
          <span>{t('Note (optional)')}</span>
          <Textarea name="note" rows={2} maxLength={500} value={note} onChange={(e) => setNote(e.target.value)} />
        </Field>
      )}
      {plans.length === 0 && <p className="text-muted-foreground text-sm">{t('Create a plan on the Subscriptions page first.')}</p>}
      {problem && <FormError>{problem}</FormError>}
      <div><Button type="submit" disabled={busy}>{t(ACTIONS.find((a) => a.key === action)!.label)}</Button></div>
    </Card>
  );
}

function InvoicesCard({ organizationId, invoices, onChanged }: {
  organizationId: string; invoices: Invoice[]; onChanged: (d: SubscriptionDetail) => void;
}) {
  const [paying, setPaying] = useState<Invoice | null>(null);
  const toast = useToast();

  async function cancel(i: Invoice) {
    try {
      onChanged(await subscriptionApi.cancelInvoice(organizationId, i.id, i.revision));
      toast('success', t('Invoice cancelled.'));
    } catch (failure) {
      toast('error', describeError(failure));
    }
  }

  return (
    <Card as="section" className="mb-5" aria-labelledby="operator-invoices-title">
      <h2 id="operator-invoices-title">{t('Invoices')}</h2>
      {invoices.length === 0 ? (
        <p className="text-muted-foreground text-sm">{t('No invoices yet.')}</p>
      ) : (
        <Table aria-label={t('Invoices')}>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Number')}</TableHead>
              <TableHead scope="col">{t('Plan')}</TableHead>
              <TableHead scope="col" className="text-right">{t('Amount')}</TableHead>
              <TableHead scope="col">{t('State')}</TableHead>
              <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {invoices.map((i) => (
              <TableRow key={i.id}>
                <TableCell className="font-mono text-sm">
                  {i.number}
                  <div className="text-muted-foreground font-sans text-xs">{dateTime(i.issuedAt)} · {i.issuedByName}</div>
                </TableCell>
                <TableCell className="text-sm">{invoiceWhat(i)}</TableCell>
                <TableCell className="text-right text-sm">{som(i.amountUzs)}</TableCell>
                <TableCell>
                  {invoiceState(i)}
                  {i.state === 'paid' && (
                    <div className="text-muted-foreground text-xs">
                      {dateTime(i.paidAt)}{i.paymentMethod ? ` · ${t(METHOD_LABEL[i.paymentMethod])}` : ''}
                      {i.paymentReference ? ` · ${i.paymentReference}` : ''}
                    </div>
                  )}
                </TableCell>
                <TableCell>
                  {i.state === 'issued' && (
                    <div className="flex flex-wrap gap-1.5">
                      <Button size="sm" onClick={() => setPaying(i)}
                        aria-label={t('Record payment of {number}', { number: i.number })}>{t('Record payment')}</Button>
                      <Button size="sm" variant="outline" onClick={() => cancel(i)}
                        aria-label={t('Cancel invoice {number}', { number: i.number })}>{t('Cancel')}</Button>
                    </div>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      )}
      {paying && (
        <PaymentDialog organizationId={organizationId} invoice={paying} onClose={() => setPaying(null)}
          onPaid={(next) => { setPaying(null); onChanged(next); toast('success', t('Payment recorded; the plan applies.')); }} />
      )}
    </Card>
  );
}

const METHODS: PaymentMethod[] = ['bank_transfer', 'cash', 'card', 'other'];

function PaymentDialog({ organizationId, invoice, onClose, onPaid }: {
  organizationId: string; invoice: Invoice; onClose: () => void; onPaid: (d: SubscriptionDetail) => void;
}) {
  const [method, setMethod] = useState<PaymentMethod>('bank_transfer');
  const [reference, setReference] = useState('');
  const [problem, setProblem] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (reference.trim().length > 100) return setProblem(t('The reference can have at most 100 characters.'));
    setBusy(true);
    try {
      onPaid(await subscriptionApi.recordPayment(organizationId, invoice.id, method, reference.trim(), invoice.revision));
    } catch (failure) {
      setProblem(describeError(failure));
      setBusy(false);
    }
  }

  return (
    <Dialog title={t('Record payment of {number}', { number: invoice.number })} onClose={onClose}>
      <form onSubmit={onSubmit} noValidate className="grid gap-3">
        <p className="text-sm">{t('{plan} × {periods}, {amount}', { plan: invoice.planName, periods: invoice.periods, amount: som(invoice.amountUzs) })}</p>
        <fieldset className="grid gap-1.5">
          <legend className="mb-1 text-sm font-medium">{t('Paid by')}</legend>
          {METHODS.map((m) => (
            <label key={m} className="flex items-center gap-2 text-sm">
              <input type="radio" name="method" checked={method === m} onChange={() => setMethod(m)} />
              {t(METHOD_LABEL[m])}
            </label>
          ))}
        </fieldset>
        <Field>
          <span>{t('Reference (optional)')}</span>
          <Input name="reference" maxLength={100} value={reference} onChange={(e) => setReference(e.target.value)}
            placeholder={t('For example: payment order number')} />
        </Field>
        {problem && <FormError>{problem}</FormError>}
        <div className="mt-2 flex flex-wrap justify-end gap-2">
          <Button type="button" variant="outline" onClick={onClose}>{t('Cancel')}</Button>
          <Button type="submit" disabled={busy}>{t('Record payment')}</Button>
        </div>
      </form>
    </Dialog>
  );
}

const CODE_LABEL = { open: L('Open'), redeemed: L('Entered'), cancelled: L('Cancelled'), expired: L('Expired') };
const CODE_TONE = { open: 'info', redeemed: 'success', cancelled: 'neutral', expired: 'neutral' } as const;

function CodesCard({ organizationId, codes, onChanged }: {
  organizationId: string; codes: ActivationCode[]; onChanged: (d: SubscriptionDetail) => void;
}) {
  const toast = useToast();
  if (codes.length === 0) return null;
  async function cancel(c: ActivationCode) {
    try {
      onChanged(await subscriptionApi.cancelCode(organizationId, c.id));
      toast('success', t('Activation code cancelled.'));
    } catch (failure) {
      toast('error', describeError(failure));
    }
  }
  return (
    <Card as="section" className="mb-5" aria-labelledby="codes-title">
      <h2 id="codes-title">{t('Activation codes')}</h2>
      <Table aria-label={t('Activation codes')}>
        <TableHeader>
          <TableRow>
            <TableHead scope="col">{t('Plan')}</TableHead>
            <TableHead scope="col">{t('Issued')}</TableHead>
            <TableHead scope="col">{t('State')}</TableHead>
            <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {codes.map((c) => (
            <TableRow key={c.id}>
              <TableCell className="text-sm">
                {c.planName}
                <div className="text-muted-foreground text-xs">
                  {t('{devices} computers, {period}', { devices: c.deviceLimit, period: period(c.periodDays) })}
                </div>
              </TableCell>
              <TableCell className="text-sm">{dateTime(c.createdAt)} · {c.createdByName}</TableCell>
              <TableCell>
                <Badge variant={CODE_TONE[c.state]}>{t(CODE_LABEL[c.state])}</Badge>
                <div className="text-muted-foreground text-xs">
                  {c.state === 'open' ? t('valid until {time}', { time: dateTime(c.expiresAt) })
                    : c.finishedAt ? `${dateTime(c.finishedAt)}${c.finishedByName ? ` · ${c.finishedByName}` : ''}` : ''}
                </div>
              </TableCell>
              <TableCell>
                {c.state === 'open' && (
                  <Button size="sm" variant="outline" onClick={() => cancel(c)}>{t('Cancel code')}</Button>
                )}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </Card>
  );
}
