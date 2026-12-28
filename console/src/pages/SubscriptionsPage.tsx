import { useState, type FormEvent } from 'react';
import { Link } from 'react-router';
import { ApiError, describeError } from '../api/client';
import {
  period, som, STATE_BADGE, STATE_LABEL, subscriptionApi, type PlanInput, type SubscriptionPlan,
  type SubscriptionState, planLabel } from '../api/subscriptions';
import { EmptyState, ErrorState, Loading } from '../components/States';
import { UsageBar } from '../components/SubscriptionStatusCard';
import { useToast } from '../components/Toasts';
import { useLoad } from '../components/useLoad';
import { dateTime } from '../format';
import { t } from '../i18n';
import { FormError } from '../components/ui/alert';
import { Badge } from '../components/ui/badge';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { Field } from '../components/ui/field';
import { Input } from '../components/ui/input';
import { PageActions, PageHeader } from '../components/ui/page-header';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../components/ui/table';

const STATES: SubscriptionState[] = ['active', 'expiring', 'grace', 'blocked', 'none'];

/** The plan rules of the server (D-218). Returns the field and its sentence, or null. */
export function planProblem(p: { name: string; deviceLimit: string; periodDays: string; priceUzs: string }):
  { field: string; text: string } | null {
  const name = p.name.trim();
  if (!name || name.length > 60) return { field: 'name', text: t('Enter a plan name of at most 60 characters.') };
  if (!whole(p.deviceLimit, 1, 100_000)) return { field: 'deviceLimit', text: t('Enter a device limit from 1 to 100,000.') };
  if (!whole(p.periodDays, 1, 1100)) return { field: 'periodDays', text: t('Enter a period from 1 to 1,100 days.') };
  if (!whole(p.priceUzs, 0, 100_000_000_000)) return { field: 'priceUzs', text: t('Enter a price in som, 0 or more.') };
  return null;
}

export function whole(value: string, min: number, max: number): boolean {
  const v = value.trim();
  return /^\d{1,12}$/.test(v) && Number(v) >= min && Number(v) <= max;
}

/**
 * Map 17.1, 17.9 (D-218): for the Platform Operator, every organization's subscription with the use of its computers,
 * the totals and payments, and the plans.
 */
export function SubscriptionsPage() {
  const overview = useLoad((signal) => subscriptionApi.overview(signal), []);
  const o = overview.data;
  return (
    <section aria-labelledby="subscriptions-title">
      <PageHeader>
        <div>
          <h1 id="subscriptions-title">{t('Subscriptions')}</h1>
          <p className="text-muted-foreground">
            {t('Plans, the subscription of each organization, its computers and payments.')}
          </p>
        </div>
        <PageActions>
          <Button variant="outline" onClick={overview.reload} disabled={overview.loading}>{t('Refresh')}</Button>
        </PageActions>
      </PageHeader>
      {overview.loading && !o ? (
        <Loading label={t('Loading subscriptions')} />
      ) : overview.error ? (
        <ErrorState message={describeError(overview.error)} onRetry={overview.reload} />
      ) : o ? (
        <>
          <div className="mb-5 grid gap-3 sm:grid-cols-2 lg:grid-cols-4" data-testid="subscription-totals">
            <Stat label={t('Computers in use')} value={String(o.devicesUsed)} />
            <Stat label={t('Paid in 30 days')} value={som(o.paidLast30Days)} />
            <Stat label={t('Paid in 365 days')} value={som(o.paidLast365Days)} />
            <Stat label={t('Open invoices')} value={`${o.openInvoices} · ${som(o.openInvoicesAmount)}`} />
          </div>
          <Card className="mb-5">
            <h2>{t('Organizations by state')}</h2>
            <div className="flex flex-wrap gap-2">
              {STATES.map((s) => (
                <Badge key={s} variant={STATE_BADGE[s]}>{t(STATE_LABEL[s])}: {o.byState[s] ?? 0}</Badge>
              ))}
            </div>
          </Card>
          <Card className="mb-5">
            <h2>{t('Organizations')}</h2>
            {o.items.length === 0 ? (
              <EmptyState title={t('No organizations yet')}>{t('Organizations you create appear here.')}</EmptyState>
            ) : (
              <Table aria-label={t('Subscriptions of the organizations')}>
                <TableHeader>
                  <TableRow>
                    <TableHead scope="col">{t('Organization')}</TableHead>
                    <TableHead scope="col">{t('Plan')}</TableHead>
                    <TableHead scope="col">{t('Ends')}</TableHead>
                    <TableHead scope="col">{t('Computers')}</TableHead>
                    <TableHead scope="col" className="text-right">{t('Paid in 365 days')}</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {o.items.map((i) => (
                    <TableRow key={i.organizationId}>
                      <TableCell>
                        <Link to={`/subscriptions/${i.organizationId}`}>{i.name}</Link>
                        <div className="text-muted-foreground text-xs">{i.signInName}</div>
                      </TableCell>
                      <TableCell>
                        <span className="mr-2 text-sm">{planLabel(i.subscription.planName)}</span>
                        <Badge variant={STATE_BADGE[i.subscription.state]}>{t(STATE_LABEL[i.subscription.state])}</Badge>
                        {i.openInvoices > 0 && (
                          <div className="text-muted-foreground text-xs">{t('{count} open invoices', { count: i.openInvoices })}</div>
                        )}
                      </TableCell>
                      <TableCell className="text-sm">{dateTime(i.subscription.endsAt)}</TableCell>
                      <TableCell><UsageBar used={i.subscription.devicesUsed} limit={i.subscription.deviceLimit} /></TableCell>
                      <TableCell className="text-right text-sm">{som(i.paidLast365Days)}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            )}
            {o.truncated && <p className="text-muted-foreground mt-2 text-xs">{t('Only the first 1,000 organizations are shown.')}</p>}
          </Card>
        </>
      ) : null}
      <PlansSection />
    </section>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <Card>
      <div className="text-muted-foreground text-sm">{label}</div>
      <div className="mt-1 text-xl font-semibold">{value}</div>
    </Card>
  );
}

/** 17.1: the plans the operator sells; an archived plan stays on subscriptions that have it but is not offered. */
function PlansSection() {
  const plans = useLoad((signal) => subscriptionApi.plans(signal), []);
  const [editing, setEditing] = useState<SubscriptionPlan | null>(null);
  return (
    <section aria-labelledby="plans-title">
      <h2 id="plans-title">{t('Plans')}</h2>
      <PlanForm key={editing?.id ?? 'new'} plan={editing} onDone={() => { setEditing(null); plans.reload(); }}
        onCancel={() => setEditing(null)} />
      {plans.loading && !plans.data ? (
        <Loading label={t('Loading plans')} />
      ) : plans.error ? (
        <ErrorState message={describeError(plans.error)} onRetry={plans.reload} />
      ) : plans.data && plans.data.items.length === 0 ? (
        <EmptyState title={t('No plans yet')}>{t('New organizations start with a trial of 30 days and 10 computers.')}</EmptyState>
      ) : plans.data ? (
        <Table aria-label={t('Plans')}>
          <TableHeader>
            <TableRow>
              <TableHead scope="col">{t('Name')}</TableHead>
              <TableHead scope="col" className="text-right">{t('Computers')}</TableHead>
              <TableHead scope="col">{t('Period')}</TableHead>
              <TableHead scope="col" className="text-right">{t('Price')}</TableHead>
              <TableHead scope="col"><span className="sr-only">{t('Actions')}</span></TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {plans.data.items.map((p) => (
              <TableRow key={p.id}>
                <TableCell>
                  {p.name} {p.archived && <Badge variant="neutral">{t('Archived')}</Badge>}
                </TableCell>
                <TableCell className="text-right">{p.deviceLimit}</TableCell>
                <TableCell>{period(p.periodDays)}</TableCell>
                <TableCell className="text-right">{som(p.priceUzs)}</TableCell>
                <TableCell>
                  <Button variant="outline" size="sm" onClick={() => setEditing(p)}
                    aria-label={t('Change plan {name}', { name: p.name })}>{t('Change')}</Button>
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      ) : null}
    </section>
  );
}

function PlanForm({ plan, onDone, onCancel }: { plan: SubscriptionPlan | null; onDone: () => void; onCancel: () => void }) {
  const [name, setName] = useState(plan?.name ?? '');
  const [deviceLimit, setDeviceLimit] = useState(plan ? String(plan.deviceLimit) : '');
  const [periodDays, setPeriodDays] = useState(plan ? String(plan.periodDays) : '365');
  const [priceUzs, setPriceUzs] = useState(plan ? String(plan.priceUzs) : '');
  const [archived, setArchived] = useState(plan?.archived ?? false);
  const [problem, setProblem] = useState<{ field: string | null; text: string } | null>(null);
  const [busy, setBusy] = useState(false);
  const toast = useToast();

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    const issue = planProblem({ name, deviceLimit, periodDays, priceUzs });
    setProblem(issue);
    if (issue) return;
    const input: PlanInput = { name: name.trim(), deviceLimit: Number(deviceLimit), periodDays: Number(periodDays),
      priceUzs: Number(priceUzs), archived };
    setBusy(true);
    try {
      if (plan) await subscriptionApi.changePlan(plan.id, input, plan.revision);
      else await subscriptionApi.createPlan(input);
      toast('success', plan ? t('Plan saved.') : t('Plan created.'));
      setBusy(false);
      onDone();
    } catch (failure) {
      setBusy(false);
      setProblem(failure instanceof ApiError && failure.code === 'name_used'
        ? { field: 'name', text: t('A plan with this name exists.') }
        : { field: failure instanceof ApiError ? failure.field ?? null : null, text: describeError(failure) });
    }
  }

  const title = plan ? t('Change plan {name}', { name: plan.name }) : t('New plan');
  return (
    <Card as="form" className="mb-4 grid gap-3" onSubmit={onSubmit} noValidate aria-label={title}>
      <h3 className="mb-0">{title}</h3>
      <div className="flex flex-wrap items-end gap-3 [&>label]:mb-0">
        <Field className="min-w-48 flex-1">
          <span>{t('Name')}</span>
          <Input name="plan-name" maxLength={60} value={name} onChange={(e) => setName(e.target.value)}
            aria-invalid={problem?.field === 'name'} placeholder={t('For example: School 50')} />
        </Field>
        <Field>
          <span>{t('Device limit')}</span>
          <Input name="plan-devices" inputMode="numeric" className="w-28" value={deviceLimit}
            onChange={(e) => setDeviceLimit(e.target.value)} aria-invalid={problem?.field === 'deviceLimit'} />
        </Field>
        <Field>
          <span>{t('Period (days)')}</span>
          <Input name="plan-days" inputMode="numeric" className="w-28" value={periodDays}
            onChange={(e) => setPeriodDays(e.target.value)} aria-invalid={problem?.field === 'periodDays'} />
        </Field>
        <Field>
          <span>{t('Price (UZS)')}</span>
          <Input name="plan-price" inputMode="numeric" className="w-40" value={priceUzs}
            onChange={(e) => setPriceUzs(e.target.value)} aria-invalid={problem?.field === 'priceUzs'} />
        </Field>
      </div>
      {plan && (
        <label className="flex items-center gap-2 text-sm">
          <input type="checkbox" checked={archived} onChange={(e) => setArchived(e.target.checked)} />
          {t('Archived: no longer offered; subscriptions that have it keep it')}
        </label>
      )}
      {problem && <FormError>{problem.text}</FormError>}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={busy}>{plan ? t('Save plan') : t('Create plan')}</Button>
        {plan && <Button type="button" variant="outline" onClick={onCancel}>{t('Cancel')}</Button>}
      </div>
    </Card>
  );
}
