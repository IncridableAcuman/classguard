--liquibase formatted sql

--changeset cgt:1
SET LOCAL ROLE cgt_owner; CREATE TABLE cgt_audit.t6 (id int); RESET ROLE;

--changeset cgt:2
CREATE TABLE cgt_app.t6_who AS SELECT current_user::text AS who;
