CREATE TABLE transfers (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,

    source_account_id BIGINT NOT NULL,
    destination_account_id BIGINT NOT NULL,

    amount NUMERIC(19, 2) NOT NULL,
    status VARCHAR(20) NOT NULL,

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_transfers_source_account
        FOREIGN KEY (source_account_id)
        REFERENCES accounts (id)
        ON DELETE RESTRICT,

    CONSTRAINT fk_transfers_destination_account
        FOREIGN KEY (destination_account_id)
        REFERENCES accounts (id)
        ON DELETE RESTRICT,

    CONSTRAINT chk_transfers_different_accounts
        CHECK (source_account_id <> destination_account_id),

    CONSTRAINT chk_transfers_positive_amount
        CHECK (amount > 0),

    CONSTRAINT chk_transfers_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED'))
);

CREATE INDEX idx_transfers_source_account
    ON transfers (source_account_id);

CREATE INDEX idx_transfers_destination_account
    ON transfers (destination_account_id);

CREATE INDEX idx_transfers_status_created_at
    ON transfers (status, created_at);
