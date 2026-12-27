import { L, locale, t } from '../i18n';
import { request } from './client';

/**
 * Map section 17, subscription and licensing (D-218 to D-221): the organization's own subscription, and the Platform
 * Operator's plans, subscriptions, activation codes, invoices and payments.
 */

export type SubscriptionState = 'none' | 'active' | 'expiring' | 'grace' | 'read_only';
export type PaymentMethod = 'bank_transfer' | 'cash' | 'card' | 'other' | 'payme' | 'click';

/** Online payment of an issued invoice (map 17.7, D-245). */
export type PaymentProvider = 'payme' | 'click';

export interface SubscriptionStatus {
  state: SubscriptionState;
  planName: string | null;
  trial: boolean;
  deviceLimit: number | null;
  devicesUsed: number;
  startsAt: string | null;
  endsAt: string | null;
  readOnlyFrom: string | null;
  daysLeft: number | null;
}

export interface SubscriptionPlan {
  id: string;
  name: string;
  deviceLimit: number;
  periodDays: number;
  priceUzs: number;
  archived: boolean;
  changedAt: string;
  changedByName: string;
  revision: number;
}

export interface PlanInput {
  name: string;
  deviceLimit: number;
  periodDays: number;
  priceUzs: number;
  archived?: boolean;
}

export type EventKind = 'trial_started' | 'activated' | 'code_issued' | 'code_cancelled' | 'code_redeemed'
  | 'invoice_issued' | 'invoice_paid' | 'invoice_cancelled';

export interface SubscriptionEvent {
  id: string;
  occurredAt: string;
  kind: EventKind;
  actorName: string;
  planName: string | null;
  deviceLimit: number | null;
  endsAt: string | null;
  amountUzs: number | null;
  note: string | null;
}

export interface ActivationCode {
  id: string;
  planName: string;
  deviceLimit: number;
  periodDays: number;
  state: 'open' | 'redeemed' | 'cancelled' | 'expired';
  createdAt: string;
  createdByName: string;
  expiresAt: string;
  finishedAt: string | null;
  finishedByName: string | null;
}

export interface Invoice {
  id: string;
  number: string;
  issuedAt: string;
  planName: string;
  deviceLimit: number;
  periodDays: number;
  periods: number;
  amountUzs: number;
  state: 'issued' | 'paid' | 'cancelled';
  issuedByName: string;
  paidAt: string | null;
  paymentMethod: PaymentMethod | null;
  paymentReference: string | null;
  finishedAt: string | null;
  finishedByName: string | null;
  revision: number;
}

export interface SubscriptionDetail {
  organizationId: string;
  name: string;
  signInName: string;
  organizationState: string;
  subscription: SubscriptionStatus;
  events: SubscriptionEvent[];
  codes: ActivationCode[];
  invoices: Invoice[];
}

export interface SubscriptionOverviewItem {
  organizationId: string;
  name: string;
  signInName: string;
  organizationState: string;
  subscription: SubscriptionStatus;
  openInvoices: number;
  paidLast365Days: number;
}

export interface SubscriptionOverview {
  items: SubscriptionOverviewItem[];
  byState: Record<SubscriptionState, number>;
  devicesUsed: number;
  paidLast30Days: number;
  paidLast365Days: number;
  openInvoices: number;
  openInvoicesAmount: number;
  truncated: boolean;
}

const org = (id: string) => `/api/v1/organizations/${encodeURIComponent(id)}`;

export const subscriptionApi = {
  own: (signal?: AbortSignal) => request<SubscriptionStatus>('/api/v1/subscription', { signal }),
  ownHistory: (signal?: AbortSignal) =>
    request<{ events: SubscriptionEvent[]; invoices: Invoice[] }>('/api/v1/subscription/history', { signal }),
  paymentProviders: (signal?: AbortSignal) =>
    request<{ providers: PaymentProvider[] }>('/api/v1/subscription/payment-providers', { signal }),
  paymentLink: (invoiceId: string, provider: PaymentProvider, language: string) =>
    request<{ url: string }>(`/api/v1/subscription/invoices/${encodeURIComponent(invoiceId)}/payment-link?provider=${
      provider}&language=${encodeURIComponent(language)}`),
  activate: (code: string) =>
    request<SubscriptionStatus & { activatedPlan: string }>('/api/v1/subscription/activation', {
      method: 'POST', body: { code },
    }),

  plans: (signal?: AbortSignal) => request<{ items: SubscriptionPlan[] }>('/api/v1/subscription-plans', { signal }),
  createPlan: (plan: PlanInput) => request<SubscriptionPlan>('/api/v1/subscription-plans', { method: 'POST', body: plan }),
  changePlan: (id: string, plan: PlanInput, revision: number) =>
    request<SubscriptionPlan>(`/api/v1/subscription-plans/${encodeURIComponent(id)}`, {
      method: 'PUT', body: { ...plan, revision },
    }),

  overview: (signal?: AbortSignal) => request<SubscriptionOverview>('/api/v1/subscriptions', { signal }),
  detail: (id: string, signal?: AbortSignal) => request<SubscriptionDetail>(`${org(id)}/subscription`, { signal }),
  applyPlan: (id: string, planId: string, periods: number, note: string) =>
    request<SubscriptionDetail>(`${org(id)}/subscription`, {
      method: 'POST', body: { planId, periods, note: note || null },
    }),
  issueCode: (id: string, planId: string, periods: number) =>
    request<{ code: string; issued: ActivationCode; subscription: SubscriptionDetail }>(`${org(id)}/activation-codes`, {
      method: 'POST', body: { planId, periods },
    }),
  cancelCode: (id: string, codeId: string) =>
    request<SubscriptionDetail>(`${org(id)}/activation-codes/${encodeURIComponent(codeId)}`, { method: 'DELETE' }),
  issueInvoice: (id: string, planId: string, periods: number, amountUzs: number | null) =>
    request<SubscriptionDetail>(`${org(id)}/invoices`, { method: 'POST', body: { planId, periods, amountUzs } }),
  recordPayment: (id: string, invoiceId: string, method: PaymentMethod, reference: string, revision: number) =>
    request<SubscriptionDetail>(`${org(id)}/invoices/${encodeURIComponent(invoiceId)}/payment`, {
      method: 'POST', body: { method, reference: reference || null, revision },
    }),
  cancelInvoice: (id: string, invoiceId: string, revision: number) =>
    request<SubscriptionDetail>(`${org(id)}/invoices/${encodeURIComponent(invoiceId)}/cancellation`, {
      method: 'POST', body: { revision },
    }),
};

/** Labels shared by the pages. */
export const STATE_LABEL: Record<SubscriptionState, string> = {
  none: L('No subscription'),
  active: L('Active'),
  expiring: L('Ending soon'),
  grace: L('Grace period'),
  read_only: L('Read-only'),
};

export const STATE_BADGE: Record<SubscriptionState, 'neutral' | 'success' | 'warning' | 'danger' | 'info'> = {
  none: 'neutral',
  active: 'success',
  expiring: 'warning',
  grace: 'danger',
  read_only: 'danger',
};

export const EVENT_LABEL: Record<EventKind, string> = {
  trial_started: L('Trial started'),
  activated: L('Plan applied by the operator'),
  code_issued: L('Activation code issued'),
  code_cancelled: L('Activation code cancelled'),
  code_redeemed: L('Activation code entered'),
  invoice_issued: L('Invoice issued'),
  invoice_paid: L('Invoice paid'),
  invoice_cancelled: L('Invoice cancelled'),
};

export const METHOD_LABEL: Record<PaymentMethod, string> = {
  bank_transfer: L('Bank transfer'),
  cash: L('Cash'),
  card: L('Card'),
  other: L('Other'),
  payme: 'Payme',
  click: 'Click',
};

/** An amount in Uzbek som, grouped in the console language. */
export const som = (amount: number | null | undefined) =>
  (amount == null ? '—' : t('{amount} UZS', { amount: new Intl.NumberFormat(locale()).format(amount) }));

/** "365 days" as "1 year", "30 days" as "30 days". */
export function period(days: number): string {
  if (days % 365 === 0) return days === 365 ? t('1 year') : t('{count} years', { count: days / 365 });
  return days === 1 ? t('1 day') : t('{count} days', { count: days });
}
