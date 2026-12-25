--liquibase formatted sql

--changeset classguard:0001-structure-version
--comment: Change file 1 (D-95): the structure version, exactly one row. Owner: migration. Application: read only. The server refuses to start unless the version is the one of its build (D-94).
CREATE TABLE app.structure_version (
    singleton boolean NOT NULL DEFAULT true PRIMARY KEY CHECK (singleton),
    version integer NOT NULL CHECK (version > 0)
);
INSERT INTO app.structure_version (version) VALUES (1);
REVOKE ALL ON app.structure_version FROM PUBLIC;
GRANT SELECT ON app.structure_version TO classguard_app;
