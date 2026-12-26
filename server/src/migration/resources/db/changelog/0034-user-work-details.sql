--liquibase formatted sql

--changeset classguard:0034-user-work-details splitStatements:false
--comment: Map 4.12 (D-193, D-194): two optional work details of a user for the employee directory: a job title (1 to 100 characters, trimmed, no control character) and a work phone (an optional +, then digits, spaces, hyphens and brackets, 5 to 32 characters, starting and ending with a digit). Set by the user in the profile or by a holder of user.manage within its reach; both may be empty (NULL).
ALTER TABLE app.user_account
    ADD COLUMN job_title text CHECK (length(job_title) BETWEEN 1 AND 100 AND job_title = btrim(job_title)
        AND job_title !~ '[[:cntrl:]]'),
    ADD COLUMN work_phone text CHECK (work_phone ~ '^\+?[0-9][0-9 ()-]{3,30}[0-9]$');
GRANT UPDATE (job_title, work_phone) ON app.user_account TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 34 WHERE version = 33;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
