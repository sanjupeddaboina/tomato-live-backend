-- ============================================
-- Migration V2: Add User Phone Number
-- ============================================

ALTER TABLE users
    ADD COLUMN phone_number VARCHAR(15) NOT NULL;

ALTER TABLE users
    ADD CONSTRAINT uq_users_phone_number
        UNIQUE (phone_number);

ALTER TABLE users
    ADD CONSTRAINT chk_users_phone_number
        CHECK (phone_number ~ '^[6-9][0-9]{9}$');