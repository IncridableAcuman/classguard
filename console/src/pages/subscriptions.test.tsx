import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { Invoice, SubscriptionDetail, SubscriptionPlan, SubscriptionStatus } from '../api/subscriptions';
import * as navigate from '../lib/navigate';
import { renderAt } from '../test/render';
import { error, fakeServer, me } from '../test/server';
import { codeProblem } from './SubscriptionPage';
import { planProblem } from './SubscriptionsPage';

const OWNER = me(['organization.manage', 'user.manage', 'device.read'], 'owner');
const OPERATOR = { ...me(['org.manage', 'service.view'], 'platform_operator'), organization: null };
const ORG = '44444444-4444-4444-8444-444444444444';

function status(overrides: Partial<SubscriptionStatus> = {}): SubscriptionStatus {
  return {
    state: 'active', planName: 'School 50', trial: false, deviceLimit: 50, devicesUsed: 31,
    startsAt: '2026-12-01T00:00:00Z', endsAt: '2027-12-01T00:00:00Z', blockedFrom: '2027-12-08T00:00:00Z',
    daysLeft: 339, ...overrides,
  };
}

const PLAN: SubscriptionPlan = {
  id: 'p-1', name: 'School 50', deviceLimit: 50, periodDays: 365, priceUzs: 6000000, archived: false,
  changedAt: '2026-12-01T00:00:00Z', changedByName: 'Op', revision: 2,
};

const INVOICE: Invoice = {
  id: 'i-1', number: 'CG-20261227-ABC123', issuedAt: '2026-12-27T08:00:00Z', planName: 'School 50', deviceLimit: 50,
  periodDays: 365, periods: 1, amountUzs: 6000000, state: 'issued', issuedByName: 'Op', paidAt: null,
  paymentMethod: null, paymentReference: null, finishedAt: null, finishedByName: null, revision: 1, perComputer: false,
};

const QUOTE = {
  computers: 50, months: 1, pricePerComputerMonthUzs: 5000, monthsUzs: 250000, addedUzs: 0, addedDays: 0,
  amountUzs: 250000, minimumComputers: 31, startsAt: '2027-12-01T00:00:00Z', endsAt: '2027-12-31T00:00:00Z',
};

function detail(overrides: Partial<SubscriptionDetail> = {}): SubscriptionDetail {
  return {
    organizationId: ORG, name: 'School 7', signInName: 'school-7', organizationState: 'active',
    subscription: status({ planName: 'Trial', trial: true, deviceLimit: 10, devicesUsed: 4 }),
    events: [{ id: 'e-1', occurredAt: '2026-12-01T00:00:00Z', kind: 'trial_started', actorName: 'Op', planName: 'Trial',
      deviceLimit: 10, endsAt: '2026-12-31T00:00:00Z', amountUzs: null, note: null }],
    codes: [], invoices: [INVOICE], ...overrides,
  };
}

describe('subscription rules', () => {
  it('follow the server', () => {
    expect(codeProblem('ABCD-EFGH-JKLM-NP23')).toBeNull();
    expect(codeProblem('abcd efgh jklm np23')).toBeNull();
    expect(codeProblem('ABCD-EFGH-JKLM-NP2')).not.toBeNull();
    expect(codeProblem('ABCD-EFGH-JKLM-NP20')).not.toBeNull();
    expect(planProblem({ name: 'A', deviceLimit: '10', periodDays: '365', priceUzs: '0' })).toBeNull();
    expect(planProblem({ name: '', deviceLimit: '10', periodDays: '365', priceUzs: '0' })?.field).toBe('name');
    expect(planProblem({ name: 'A', deviceLimit: '0', periodDays: '365', priceUzs: '0' })?.field).toBe('deviceLimit');
    expect(planProblem({ name: 'A', deviceLimit: '1', periodDays: '1101', priceUzs: '0' })?.field).toBe('periodDays');
    expect(planProblem({ name: 'A', deviceLimit: '1', periodDays: '30', priceUzs: '-1' })?.field).toBe('priceUzs');
  });
});

describe('own subscription (map 17.2 to 17.5, 17.8)', () => {
  it('shows the plan and use, enters a code and lists the history', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OWNER },
      'GET /api/v1/subscription': { status: 200, body: status() },
      'GET /api/v1/subscription/history': { status: 200, body: { events: detail().events, invoices: [INVOICE] } },
      'GET /api/v1/subscription/payment-providers': { status: 200, body: { providers: [] } },
      'POST /api/v1/subscription/activation': error(422, 'code_refused', 'code'),
      'GET /api/v1/subscription/quote': { status: 200, body: QUOTE },
    });
    renderAt('/subscription');
    const user = userEvent.setup();
    const card = await screen.findByRole('region', { name: 'Subscription state' });
    expect(within(card).getByText('31 of 50 computers')).toBeInTheDocument();
    expect(within(card).getByText('Active')).toBeInTheDocument();
    expect(await screen.findByText('CG-20261227-ABC123')).toBeInTheDocument();
    expect(screen.getByText('Trial started')).toBeInTheDocument();
    const form = screen.getByRole('form', { name: 'Enter an activation code' });
    await user.type(within(form).getByLabelText('Activation code'), 'nope');
    await user.click(within(form).getByRole('button', { name: 'Activate' }));
    expect(await within(form).findByText(/16 characters/)).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/subscription/activation')).toHaveLength(0);
    await user.clear(within(form).getByLabelText('Activation code'));
    await user.type(within(form).getByLabelText('Activation code'), 'abcd-efgh-jklm-np23');
    await user.click(within(form).getByRole('button', { name: 'Activate' }));
    expect(await within(form).findByText(/This activation code is not valid/)).toBeInTheDocument();
    expect(s.callsTo('POST /api/v1/subscription/activation')[0]?.body).toEqual({ code: 'abcd-efgh-jklm-np23' });
  });

  it('pays an open invoice with Payme or Click (map 17.7)', async () => {
    const open = vi.spyOn(navigate, 'openExternal').mockImplementation(() => {});
    const paid: Invoice = { ...INVOICE, id: 'i-2', number: 'CG-20261201-PAID01', state: 'paid',
      paidAt: '2026-12-02T08:00:00Z', paymentMethod: 'click', paymentReference: '5002' };
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OWNER },
      'GET /api/v1/subscription': { status: 200, body: status() },
      'GET /api/v1/subscription/history': { status: 200, body: { events: [], invoices: [INVOICE, paid] } },
      'GET /api/v1/subscription/payment-providers': { status: 200, body: { providers: ['payme', 'click'] } },
      'GET /api/v1/subscription/invoices/i-1/payment-link': { status: 200, body: { url: 'https://checkout.paycom.uz/bT0x' } },
      'GET /api/v1/subscription/quote': { status: 200, body: QUOTE },
    });
    renderAt('/subscription');
    const user = userEvent.setup();
    const pay = await screen.findByRole('button', { name: 'Pay invoice CG-20261227-ABC123 with Payme' });
    expect(screen.getByRole('button', { name: 'Pay invoice CG-20261227-ABC123 with Click' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /CG-20261201-PAID01/ })).not.toBeInTheDocument();
    await user.click(pay);
    await waitFor(() => expect(open).toHaveBeenCalledWith('https://checkout.paycom.uz/bT0x'));
    const call = s.callsTo('GET /api/v1/subscription/invoices/i-1/payment-link')[0];
    expect(call?.query.get('provider')).toBe('payme');
    expect(call?.query.get('language')).toBe('en');
    open.mockRestore();
  });

  it('warns every member in the grace period, with the link only for the owner', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(['device.read'], 'teacher') },
      'GET /api/v1/subscription': { status: 200, body: status({ state: 'grace', daysLeft: -3 }) },
    });
    renderAt('/subscription');
    const banner = await screen.findByTestId('subscription-banner');
    expect(banner).toHaveTextContent('otherwise the console closes until it is paid');
    expect(within(banner).queryByRole('link')).not.toBeInTheDocument();
    expect(await screen.findByText(/The owner of your organization pays/)).toBeInTheDocument();
    expect(screen.queryByRole('form', { name: 'Enter an activation code' })).not.toBeInTheDocument();
  });

  it('says when every computer of the plan is in use', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OWNER },
      'GET /api/v1/subscription': { status: 200, body: status({ devicesUsed: 50 }) },
      'GET /api/v1/subscription/history': { status: 200, body: { events: [], invoices: [] } },
      'GET /api/v1/subscription/payment-providers': { status: 200, body: { providers: [] } },
      'GET /api/v1/subscription/quote': { status: 200, body: QUOTE },
    });
    renderAt('/subscription');
    const banner = await screen.findByTestId('subscription-banner');
    expect(banner).toHaveTextContent('All 50 computers of the subscription are in use.');
    expect(within(banner).getByRole('link', { name: 'Pay the subscription' })).toBeInTheDocument();
  });

  it('orders computers for months at 5,000 per computer and pays the invoice (D-285)', async () => {
    const open = vi.spyOn(navigate, 'openExternal').mockImplementation(() => {});
    const ordered: Invoice = { ...INVOICE, id: 'i-9', number: 'CG-20261228-NEW001', planName: 'Per computer',
      deviceLimit: 40, periodDays: 30, periods: 3, amountUzs: 600000, perComputer: true };
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OWNER },
      'GET /api/v1/subscription': { status: 200, body: status({ deviceLimit: 50, devicesUsed: 31 }) },
      'GET /api/v1/subscription/history': { status: 200, body: { events: [], invoices: [ordered] } },
      'GET /api/v1/subscription/payment-providers': { status: 200, body: { providers: ['payme'] } },
      'GET /api/v1/subscription/quote': { status: 200, body: { ...QUOTE, computers: 40, months: 3, monthsUzs: 600000,
        amountUzs: 600000 } },
      'POST /api/v1/subscription/invoices': { status: 201, body: ordered },
      'POST /api/v1/subscription/invoices/i-9/cancellation': { status: 204 },
      'GET /api/v1/subscription/invoices/i-9/payment-link': { status: 200, body: { url: 'https://checkout.paycom.uz/x' } },
    });
    renderAt('/subscription');
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Pay the subscription' });
    const computers = within(form).getByLabelText('Computers');
    expect(computers).toHaveValue('50');
    await user.clear(computers);
    await user.type(computers, '20');
    expect(within(form).getByRole('alert')).toHaveTextContent('31 computers are enrolled now: order at least that many.');
    expect(within(form).getByRole('button', { name: 'Create the invoice' })).toBeDisabled();
    await user.clear(computers);
    await user.type(computers, '40');
    await user.click(within(form).getByRole('button', { name: '3 mo.' }));
    expect(await within(form).findByText('Total: 600,000 UZS')).toBeInTheDocument();
    await waitFor(() => expect(s.callsTo('GET /api/v1/subscription/quote').at(-1)?.query.get('months')).toBe('3'));
    expect(s.callsTo('GET /api/v1/subscription/quote').at(-1)?.query.get('computers')).toBe('40');
    await user.click(within(form).getByRole('button', { name: 'Create the invoice' }));
    expect(s.callsTo('POST /api/v1/subscription/invoices')[0]?.body).toEqual({ computers: 40, months: 3 });
    await user.click(await within(form).findByRole('button', { name: 'Pay invoice CG-20261228-NEW001 with Payme' }));
    await waitFor(() => expect(open).toHaveBeenCalledWith('https://checkout.paycom.uz/x'));
    expect(await screen.findByText('40 computers × 3 months')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Cancel invoice CG-20261228-NEW001' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/subscription/invoices/i-9/cancellation')).toHaveLength(1));
    open.mockRestore();
  });

  it('closes the console when blocked, except the subscription page (D-285)', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: me(['device.read'], 'teacher') },
      'GET /api/v1/subscription': { status: 200, body: status({ state: 'blocked', daysLeft: -5 }) },
    });
    renderAt('/devices');
    const closed = await screen.findByTestId('subscription-blocked');
    expect(closed).toHaveTextContent('The subscription has ended');
    expect(closed).toHaveTextContent('Ask the owner of your organization to pay the subscription.');
    expect(screen.queryByTestId('subscription-banner')).not.toBeInTheDocument();
  });

  it('sends the owner of a blocked organization to the subscription page', async () => {
    fakeServer({
      'GET /api/v1/me': { status: 200, body: OWNER },
      'GET /api/v1/subscription': { status: 200, body: status({ state: 'blocked', daysLeft: -5 }) },
      'GET /api/v1/subscription/history': { status: 200, body: { events: [], invoices: [] } },
      'GET /api/v1/subscription/payment-providers': { status: 200, body: { providers: [] } },
      'GET /api/v1/subscription/quote': { status: 200, body: QUOTE },
    });
    renderAt('/devices');
    const user = userEvent.setup();
    const closed = await screen.findByTestId('subscription-blocked');
    await user.click(within(closed).getByRole('link', { name: 'Pay the subscription' }));
    expect(await screen.findByRole('form', { name: 'Pay the subscription' })).toBeInTheDocument();
    expect(screen.queryByTestId('subscription-blocked')).not.toBeInTheDocument();
  });
});

describe('subscriptions for the Platform Operator (map 17.1, 17.6 to 17.9)', () => {
  it('shows totals and organizations, and creates a plan', async () => {
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      'GET /api/v1/subscriptions': { status: 200, body: {
        items: [{ organizationId: ORG, name: 'School 7', signInName: 'school-7', organizationState: 'active',
          subscription: status(), openInvoices: 1, paidLast365Days: 6000000 }],
        byState: { none: 0, active: 1, expiring: 0, grace: 0, read_only: 0 }, devicesUsed: 31,
        paidLast30Days: 6000000, paidLast365Days: 6000000, openInvoices: 1, openInvoicesAmount: 6000000,
        truncated: false,
      } },
      'GET /api/v1/subscription-plans': { status: 200, body: { items: [PLAN] } },
      'POST /api/v1/subscription-plans': { status: 201, body: { ...PLAN, id: 'p-2', name: 'Small' } },
    });
    renderAt('/subscriptions');
    const user = userEvent.setup();
    const totals = await screen.findByTestId('subscription-totals');
    expect(totals).toHaveTextContent('31');
    expect(totals).toHaveTextContent('6,000,000 UZS');
    expect(screen.getByRole('link', { name: 'School 7' })).toHaveAttribute('href', `/subscriptions/${ORG}`);
    expect(await screen.findByRole('button', { name: 'Change plan School 50' })).toBeInTheDocument();
    const form = screen.getByRole('form', { name: 'New plan' });
    await user.type(within(form).getByLabelText('Name'), 'Small');
    await user.click(within(form).getByRole('button', { name: 'Create plan' }));
    expect(await within(form).findByText(/device limit from 1/)).toBeInTheDocument();
    await user.type(within(form).getByLabelText('Device limit'), '20');
    await user.type(within(form).getByLabelText('Price (UZS)'), '2500000');
    await user.click(within(form).getByRole('button', { name: 'Create plan' }));
    await waitFor(() => expect(s.callsTo('POST /api/v1/subscription-plans')[0]?.body).toEqual({
      name: 'Small', deviceLimit: 20, periodDays: 365, priceUzs: 2500000, archived: false,
    }));
  });

  it('issues a code shown once, records a payment and issues an invoice', async () => {
    const paid = detail({ invoices: [{ ...INVOICE, state: 'paid', paidAt: '2026-12-27T09:00:00Z', paymentMethod: 'cash',
      revision: 2 }], subscription: status() });
    const s = fakeServer({
      'GET /api/v1/me': { status: 200, body: OPERATOR },
      [`GET /api/v1/organizations/${ORG}/subscription`]: { status: 200, body: detail() },
      'GET /api/v1/subscription-plans': { status: 200, body: { items: [PLAN, { ...PLAN, id: 'p-old', name: 'Old', archived: true }] } },
      [`POST /api/v1/organizations/${ORG}/activation-codes`]: { status: 201, body: {
        code: 'ABCD-EFGH-JKLM-NP23',
        issued: { id: 'c-1', planName: 'School 50', deviceLimit: 50, periodDays: 365, state: 'open',
          createdAt: '2026-12-27T08:00:00Z', createdByName: 'Op', expiresAt: '2027-01-26T08:00:00Z', finishedAt: null,
          finishedByName: null },
        subscription: detail(),
      } },
      [`POST /api/v1/organizations/${ORG}/invoices/i-1/payment`]: { status: 200, body: paid },
      [`POST /api/v1/organizations/${ORG}/invoices`]: error(409, 'plan_archived', 'planId'),
    });
    renderAt(`/subscriptions/${ORG}`);
    const user = userEvent.setup();
    const form = await screen.findByRole('form', { name: 'Change the subscription' });
    const plan = within(form).getByLabelText('Plan');
    expect(within(plan).queryByText(/^Old/)).not.toBeInTheDocument();

    await user.click(within(form).getByRole('radio', { name: 'Issue an activation code' }));
    await user.selectOptions(plan, 'p-1');
    await user.click(within(form).getByRole('button', { name: 'Issue an activation code' }));
    const reveal = await screen.findByRole('region', { name: 'Activation code' });
    expect(within(reveal).getByText('ABCD-EFGH-JKLM-NP23')).toBeInTheDocument();
    expect(s.callsTo(`POST /api/v1/organizations/${ORG}/activation-codes`)[0]?.body).toEqual({ planId: 'p-1', periods: 1 });
    await user.click(within(reveal).getByRole('button', { name: 'I have passed it on; hide' }));
    expect(screen.queryByText('ABCD-EFGH-JKLM-NP23')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Record payment of CG-20261227-ABC123' }));
    const dialog = await screen.findByRole('dialog');
    await user.click(within(dialog).getByLabelText('Cash'));
    await user.type(within(dialog).getByLabelText('Reference (optional)'), 'PO-17');
    await user.click(within(dialog).getByRole('button', { name: 'Record payment' }));
    await waitFor(() => expect(s.callsTo(`POST /api/v1/organizations/${ORG}/invoices/i-1/payment`)[0]?.body)
      .toEqual({ method: 'cash', reference: 'PO-17', revision: 1 }));
    expect(await screen.findByText('Paid')).toBeInTheDocument();

    await user.click(within(form).getByRole('radio', { name: 'Issue an invoice' }));
    await user.click(within(form).getByRole('button', { name: 'Issue an invoice' }));
    expect(await within(form).findByText('This plan is archived. Choose another plan.')).toBeInTheDocument();
    expect(s.callsTo(`POST /api/v1/organizations/${ORG}/invoices`)[0]?.body).toEqual({ planId: 'p-1', periods: 1, amountUzs: null });
  });
});
