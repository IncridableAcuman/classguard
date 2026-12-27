--liquibase formatted sql

--changeset classguard:0059-online-payment splitStatements:false
--comment: Map 17.7 (D-245). An organization's owner pays an issued invoice online with Payme or Click; the provider calls the server, which marks the invoice paid exactly like the operator's recorded payment (D-221). payment_transaction keeps each provider transaction. It is a platform table: the provider's calls come without an organization context, and Payme's statement lists every organization's transactions; organization_id names the organization but gives no access to it. lookup.invoice finds an issued invoice's organization by its number, before the organization context is entered.
CREATE TABLE app.payment_transaction (
    provider text NOT NULL CHECK (provider IN ('payme', 'click')),
    provider_id text NOT NULL CHECK (length(provider_id) BETWEEN 1 AND 64 AND provider_id !~ '[[:space:][:cntrl:]]'),
    prepare_id bigint GENERATED ALWAYS AS IDENTITY UNIQUE,
    organization_id uuid NOT NULL REFERENCES app.organization (id),
    invoice_id uuid NOT NULL,
    invoice_number text NOT NULL CHECK (invoice_number ~ '^CG-[0-9]{8}-[0-9A-Z]{6}$'),
    amount_tiyin bigint NOT NULL CHECK (amount_tiyin BETWEEN 1 AND 50000000000000),
    state smallint NOT NULL CHECK (state IN (1, 2, -1, -2)),
    provider_time timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    performed_at timestamptz,
    cancelled_at timestamptz,
    reason smallint CHECK (reason BETWEEN -99 AND 99),
    PRIMARY KEY (provider, provider_id),
    CHECK ((state = 2) = (performed_at IS NOT NULL AND cancelled_at IS NULL)),
    CHECK ((state < 0) = (cancelled_at IS NOT NULL)),
    CHECK ((state = 1) = (performed_at IS NULL AND cancelled_at IS NULL))
);
CREATE INDEX payment_transaction_invoice ON app.payment_transaction (organization_id, invoice_id);
CREATE INDEX payment_transaction_time ON app.payment_transaction (provider, provider_time);
-- At most one transaction of an invoice is waiting or done at a time.
CREATE UNIQUE INDEX payment_transaction_open ON app.payment_transaction (invoice_id) WHERE state IN (1, 2);

ALTER TABLE app.payment_transaction ENABLE ROW LEVEL SECURITY;
ALTER TABLE app.payment_transaction FORCE ROW LEVEL SECURITY;
CREATE POLICY payment_transaction_platform ON app.payment_transaction
    USING (current_setting('classguard.context', true) = 'platform')
    WITH CHECK (current_setting('classguard.context', true) = 'platform');
REVOKE ALL ON app.payment_transaction FROM PUBLIC;
GRANT SELECT, INSERT ON app.payment_transaction TO classguard_app;
GRANT UPDATE (state, performed_at, cancelled_at, reason) ON app.payment_transaction TO classguard_app;

ALTER TABLE app.invoice DROP CONSTRAINT invoice_payment_method_check;
ALTER TABLE app.invoice ADD CONSTRAINT invoice_payment_method_check
    CHECK (payment_method IN ('bank_transfer', 'cash', 'card', 'other', 'payme', 'click'));

GRANT SELECT (organization_id, id, number, state, amount_uzs) ON app.invoice TO classguard_lookup_owner;

SET LOCAL ROLE classguard_lookup_owner;

CREATE FUNCTION lookup.invoice(invoice_number text)
    RETURNS TABLE (organization_id uuid, invoice_id uuid, state text, amount_uzs bigint)
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
    SELECT i.organization_id, i.id, i.state, i.amount_uzs
      FROM app.invoice i
     WHERE i.number = invoice.invoice_number
$$;

REVOKE ALL ON FUNCTION lookup.invoice(text) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION lookup.invoice(text) TO classguard_app;

RESET ROLE;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 59 WHERE version = 58;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
