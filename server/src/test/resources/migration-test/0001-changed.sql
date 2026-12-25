--liquibase formatted sql

--changeset classguard:0001-structure-version logicalFilePath:db/changelog/0001-structure-version.sql
CREATE TABLE app.structure_version (
    singleton boolean NOT NULL DEFAULT true PRIMARY KEY CHECK (singleton),
    version integer NOT NULL CHECK (version > 0),
    changed text
);
INSERT INTO app.structure_version (version) VALUES (1);
