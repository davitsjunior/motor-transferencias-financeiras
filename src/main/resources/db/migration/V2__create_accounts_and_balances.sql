DROP TABLE schema_test;

CREATE TABLE accounts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_number VARCHAR(30) NOT NULL UNIQUE,
    holder_name VARCHAR(150) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_accounts_status
        CHECK (status IN ('ACTIVE', 'BLOCKED', 'CLOSED'))
);

CREATE TABLE account_balances (
    account_id BIGINT PRIMARY KEY,
    available_balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
    reserved_balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_account_balances_account
        FOREIGN KEY (account_id)
        REFERENCES accounts (id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_available_balance_non_negative
        CHECK (available_balance >= 0),

    CONSTRAINT chk_reserved_balance_non_negative
        CHECK (reserved_balance >= 0)
);
