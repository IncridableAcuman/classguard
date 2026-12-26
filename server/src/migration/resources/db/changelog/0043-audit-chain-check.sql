--liquibase formatted sql

--changeset classguard:0043-audit-chain-check splitStatements:false
--comment: FR-AUD-002 (ADR-015, device map 13.1 to 13.6): the two jobs of the audit chain. audit_anchor (every hour) saves the present value of every chain outside the database; audit_check (every day) checks every chain against its records and every value saved outside, and records the result in the platform log (audit.chain_checked). No new table: the state is in app.job and the result in the platform chain.
-- The forced row rules also bind the owner: the job rows are added in the platform context.
SELECT set_config('classguard.context', 'platform', true);
INSERT INTO app.job (name, next_start_at) VALUES ('audit_anchor', now()), ('audit_check', now());

DO $$
DECLARE
    changed integer;
BEGIN
    UPDATE app.structure_version SET version = 43 WHERE version = 42;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
