--liquibase formatted sql

--changeset classguard:0086-per-computer-subscription splitStatements:false
--comment: Per-computer pricing (D-285, map 17.1, 17.6, 17.7): the organization's owner orders N computers for 1 to 12 months at 5,000 UZS per computer and month and pays the invoice with Payme or Click. Such an invoice and the subscription it applies have no plan (plan_id NULL, not a trial); a month is 30 days. The grace period becomes 3 days and the console then closes except the subscription page (server code, no table).
DO $$
DECLARE c text;
BEGIN
    -- The subscription without a plan was only the trial: drop CHECK (trial = (plan_id IS NULL)), whatever its name.
    SELECT conname INTO c FROM pg_constraint
     WHERE conrelid = 'app.subscription'::regclass AND contype = 'c'
       AND pg_get_constraintdef(oid) LIKE '%trial = (plan_id IS NULL)%';
    IF c IS NULL THEN
        RAISE EXCEPTION 'subscription trial check not found';
    END IF;
    EXECUTE format('ALTER TABLE app.subscription DROP CONSTRAINT %I', c);
END $$;
ALTER TABLE app.subscription ADD CONSTRAINT subscription_trial_without_plan CHECK (NOT trial OR plan_id IS NULL);

ALTER TABLE app.invoice ALTER COLUMN plan_id DROP NOT NULL;
ALTER TABLE app.invoice DROP CONSTRAINT invoice_periods_check;
ALTER TABLE app.invoice ADD CONSTRAINT invoice_periods_check CHECK (periods BETWEEN 1 AND 12);
-- A per-computer invoice (no plan) counts months of 30 days.
ALTER TABLE app.invoice ADD CONSTRAINT invoice_per_computer_month CHECK (plan_id IS NOT NULL OR period_days = 30);

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 86 WHERE version = 85;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
