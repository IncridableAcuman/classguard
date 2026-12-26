--liquibase formatted sql

--changeset classguard:0049-subscription splitStatements:false
--comment: Map section 17, subscription and licensing (D-218 to D-221). Plans are kept by the Platform Operator (platform table). Each organization has at most one subscription (plan name, device limit and end copied from the plan, so the organization context never reads a platform row), a history of every change, one-time activation codes (stored only as a hash) and invoices recorded by the operator. An organization without a subscription row has no limit (created before D-218). The operator works on the customer tables inside the organization's context, as organization creation does.
CREATE TABLE app.subscription_plan (
    id uuid PRIMARY KEY,
    name text NOT NULL UNIQUE CHECK (length(name) BETWEEN 1 AND 60),
    device_limit integer NOT NULL CHECK (device_limit BETWEEN 1 AND 100000),
    period_days integer NOT NULL CHECK (period_days BETWEEN 1 AND 1100),
    price_uzs bigint NOT NULL CHECK (price_uzs BETWEEN 0 AND 100000000000),
    archived boolean NOT NULL,
    created_at timestamptz NOT NULL,
    changed_at timestamptz NOT NULL,
    changed_by_name text NOT NULL CHECK (length(changed_by_name) BETWEEN 1 AND 200),
    revision bigint NOT NULL CHECK (revision >= 1)
);

CREATE TABLE app.subscription (
    organization_id uuid PRIMARY KEY REFERENCES app.organization (id),
    plan_id uuid,
    plan_name text NOT NULL CHECK (length(plan_name) BETWEEN 1 AND 60),
    trial boolean NOT NULL,
    device_limit integer NOT NULL CHECK (device_limit BETWEEN 1 AND 100000),
    starts_at timestamptz NOT NULL,
    ends_at timestamptz NOT NULL,
    changed_at timestamptz NOT NULL,
    revision bigint NOT NULL CHECK (revision >= 1),
    CHECK (ends_at > starts_at),
    CHECK (trial = (plan_id IS NULL))
);

CREATE TABLE app.activation_code (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    code_hash text NOT NULL UNIQUE CHECK (code_hash ~ '^[0-9a-f]{64}$'),
    plan_id uuid NOT NULL,
    plan_name text NOT NULL CHECK (length(plan_name) BETWEEN 1 AND 60),
    device_limit integer NOT NULL CHECK (device_limit BETWEEN 1 AND 100000),
    period_days integer NOT NULL CHECK (period_days BETWEEN 1 AND 5500),
    state text NOT NULL CHECK (state IN ('open', 'redeemed', 'cancelled')),
    created_at timestamptz NOT NULL,
    created_by_name text NOT NULL CHECK (length(created_by_name) BETWEEN 1 AND 200),
    expires_at timestamptz NOT NULL,
    finished_at timestamptz,
    finished_by_name text CHECK (length(finished_by_name) BETWEEN 1 AND 200),
    PRIMARY KEY (organization_id, id),
    CHECK ((state = 'open') = (finished_at IS NULL))
);

CREATE TABLE app.invoice (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    number text NOT NULL UNIQUE CHECK (number ~ '^CG-[0-9]{8}-[0-9A-Z]{6}$'),
    issued_at timestamptz NOT NULL,
    plan_id uuid NOT NULL,
    plan_name text NOT NULL CHECK (length(plan_name) BETWEEN 1 AND 60),
    device_limit integer NOT NULL CHECK (device_limit BETWEEN 1 AND 100000),
    period_days integer NOT NULL CHECK (period_days BETWEEN 1 AND 5500),
    periods integer NOT NULL CHECK (periods BETWEEN 1 AND 5),
    amount_uzs bigint NOT NULL CHECK (amount_uzs BETWEEN 0 AND 500000000000),
    state text NOT NULL CHECK (state IN ('issued', 'paid', 'cancelled')),
    issued_by_name text NOT NULL CHECK (length(issued_by_name) BETWEEN 1 AND 200),
    paid_at timestamptz,
    payment_method text CHECK (payment_method IN ('bank_transfer', 'cash', 'card', 'other')),
    payment_reference text CHECK (length(payment_reference) BETWEEN 1 AND 100),
    finished_at timestamptz,
    finished_by_name text CHECK (length(finished_by_name) BETWEEN 1 AND 200),
    revision bigint NOT NULL CHECK (revision >= 1),
    PRIMARY KEY (organization_id, id),
    CHECK ((state = 'paid') = (paid_at IS NOT NULL AND payment_method IS NOT NULL)),
    CHECK ((state = 'issued') = (finished_at IS NULL))
);
CREATE INDEX invoice_time ON app.invoice (organization_id, issued_at DESC, id);

CREATE TABLE app.subscription_event (
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    id uuid NOT NULL,
    occurred_at timestamptz NOT NULL,
    kind text NOT NULL CHECK (kind IN ('trial_started', 'activated', 'code_issued', 'code_cancelled', 'code_redeemed',
        'invoice_issued', 'invoice_paid', 'invoice_cancelled')),
    actor_name text NOT NULL CHECK (length(actor_name) BETWEEN 1 AND 200),
    plan_name text CHECK (length(plan_name) BETWEEN 1 AND 60),
    device_limit integer CHECK (device_limit BETWEEN 1 AND 100000),
    ends_at timestamptz,
    amount_uzs bigint CHECK (amount_uzs >= 0),
    note text CHECK (length(note) BETWEEN 1 AND 500),
    PRIMARY KEY (organization_id, id)
);
CREATE INDEX subscription_event_time ON app.subscription_event (organization_id, occurred_at DESC, id);

ALTER TABLE app.subscription_plan ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.subscription_plan FORCE ROW LEVEL SECURITY;
CREATE POLICY subscription_plan_platform ON app.subscription_plan
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');

ALTER TABLE app.subscription ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.subscription FORCE ROW LEVEL SECURITY;
CREATE POLICY subscription_own ON app.subscription
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

ALTER TABLE app.activation_code ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.activation_code FORCE ROW LEVEL SECURITY;
CREATE POLICY activation_code_own ON app.activation_code
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

ALTER TABLE app.invoice ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.invoice FORCE ROW LEVEL SECURITY;
CREATE POLICY invoice_own ON app.invoice
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

ALTER TABLE app.subscription_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.subscription_event FORCE ROW LEVEL SECURITY;
CREATE POLICY subscription_event_own ON app.subscription_event
    USING (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid)
    WITH CHECK (current_setting('classguard.context', true) = 'organization'
           AND organization_id = nullif(current_setting('classguard.organization_id', true), '')::uuid);

REVOKE ALL ON app.subscription_plan, app.subscription, app.activation_code, app.invoice, app.subscription_event
    FROM PUBLIC;
GRANT SELECT, INSERT ON app.subscription_plan TO classguard_app;
GRANT UPDATE (name, device_limit, period_days, price_uzs, archived, changed_at, changed_by_name, revision)
    ON app.subscription_plan TO classguard_app;
GRANT SELECT, INSERT ON app.subscription TO classguard_app;
GRANT UPDATE (plan_id, plan_name, trial, device_limit, starts_at, ends_at, changed_at, revision)
    ON app.subscription TO classguard_app;
GRANT SELECT, INSERT ON app.activation_code TO classguard_app;
GRANT UPDATE (state, finished_at, finished_by_name) ON app.activation_code TO classguard_app;
GRANT SELECT, INSERT ON app.invoice TO classguard_app;
GRANT UPDATE (state, paid_at, payment_method, payment_reference, finished_at, finished_by_name, revision)
    ON app.invoice TO classguard_app;
GRANT SELECT, INSERT ON app.subscription_event TO classguard_app;

DO $$
DECLARE
    changed integer;
BEGIN
    UPDATE app.structure_version SET version = 49 WHERE version = 48;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
