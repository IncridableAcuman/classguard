--liquibase formatted sql

--changeset classguard:0079-device-networks splitStatements:false
--comment: Map 5.17 (D-273): the network adapters of the last inventory (name, hardware address, IPv4 addresses; at most 8 adapters with 4 addresses each) and, for the device list's search, their IPv4 addresses as text. NULL while the agent has not reported them; an absent list in a report leaves the stored one.
ALTER TABLE app.device_inventory
    ADD COLUMN networks jsonb CHECK (networks IS NULL OR (jsonb_typeof(networks) = 'array'
        AND jsonb_array_length(networks) <= 8 AND length(networks::text) <= 4000)),
    ADD COLUMN addresses text[] CHECK (addresses IS NULL OR (cardinality(addresses) <= 32
        AND array_position(addresses, NULL) IS NULL));
GRANT UPDATE (networks, addresses) ON app.device_inventory TO classguard_app;

DO $$
DECLARE changed integer;
BEGIN
    UPDATE app.structure_version SET version = 79 WHERE version = 78;
    GET DIAGNOSTICS changed = ROW_COUNT;
    IF changed <> 1 THEN
        RAISE EXCEPTION 'structure version: % rows changed, expected 1', changed;
    END IF;
END $$;
