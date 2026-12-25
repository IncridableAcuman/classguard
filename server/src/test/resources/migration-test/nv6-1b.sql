--liquibase formatted sql

--changeset cgt:1
SET LOCAL ROLE cgt_owner; CREATE TABLE cgt_audit.t6 (id int);
