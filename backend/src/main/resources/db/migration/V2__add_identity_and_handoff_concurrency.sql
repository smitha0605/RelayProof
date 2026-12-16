
-- 1. Add first-login password change requirement.
ALTER TABLE app_user
    ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT TRUE;


-- 2. Replace case-sensitive email uniqueness.
ALTER TABLE app_user
    DROP CONSTRAINT app_user_email_key;

CREATE UNIQUE INDEX uq_app_user_email_lower
    ON app_user (LOWER(email));


-- 3. Add optimistic locking support to handoffs.
ALTER TABLE handoff
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
