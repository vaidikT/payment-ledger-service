-- Accounts hold a cached balance; the ledger_entries table is the source of truth.
CREATE TABLE accounts (
    id          UUID           PRIMARY KEY,
    owner_name  VARCHAR(120)   NOT NULL,
    currency    VARCHAR(3)     NOT NULL,
    type        VARCHAR(10)    NOT NULL,
    status      VARCHAR(10)    NOT NULL,
    balance     NUMERIC(19, 4) NOT NULL DEFAULT 0,
    version     BIGINT         NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ    NOT NULL,
    CONSTRAINT ck_accounts_type   CHECK (type IN ('CUSTOMER', 'SYSTEM')),
    CONSTRAINT ck_accounts_status CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
    -- Last line of defence: customer accounts can never be overdrawn, even by a bug.
    CONSTRAINT ck_accounts_no_overdraft CHECK (type = 'SYSTEM' OR balance >= 0)
);

-- Exactly one settlement (system) account per currency.
CREATE UNIQUE INDEX ux_accounts_system_currency ON accounts (currency) WHERE type = 'SYSTEM';

CREATE TABLE transfers (
    id                     UUID           PRIMARY KEY,
    type                   VARCHAR(10)    NOT NULL,
    status                 VARCHAR(10)    NOT NULL,
    source_account_id      UUID           NOT NULL REFERENCES accounts (id),
    destination_account_id UUID           NOT NULL REFERENCES accounts (id),
    amount                 NUMERIC(19, 4) NOT NULL,
    currency               VARCHAR(3)     NOT NULL,
    reference              VARCHAR(140),
    reversal_of            UUID           REFERENCES transfers (id),
    created_at             TIMESTAMPTZ    NOT NULL,
    CONSTRAINT ck_transfers_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_transfers_distinct_accounts CHECK (source_account_id <> destination_account_id),
    CONSTRAINT ck_transfers_type   CHECK (type IN ('DEPOSIT', 'TRANSFER', 'REVERSAL')),
    CONSTRAINT ck_transfers_status CHECK (status IN ('COMPLETED', 'REVERSED'))
);

-- A transfer can be reversed at most once, enforced by the database.
CREATE UNIQUE INDEX ux_transfers_reversal_of ON transfers (reversal_of) WHERE reversal_of IS NOT NULL;

-- Append-only: rows are never updated or deleted.
CREATE TABLE ledger_entries (
    id            UUID           PRIMARY KEY,
    transfer_id   UUID           NOT NULL REFERENCES transfers (id),
    account_id    UUID           NOT NULL REFERENCES accounts (id),
    direction     VARCHAR(6)     NOT NULL,
    amount        NUMERIC(19, 4) NOT NULL,
    currency      VARCHAR(3)     NOT NULL,
    balance_after NUMERIC(19, 4) NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL,
    CONSTRAINT ck_entries_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT ck_entries_amount_positive CHECK (amount > 0)
);

CREATE INDEX ix_entries_account_created ON ledger_entries (account_id, created_at DESC);
CREATE INDEX ix_entries_transfer ON ledger_entries (transfer_id);

CREATE TABLE idempotency_keys (
    idempotency_key     VARCHAR(80) PRIMARY KEY,
    request_fingerprint VARCHAR(64) NOT NULL,
    transfer_id         UUID        NOT NULL REFERENCES transfers (id),
    created_at          TIMESTAMPTZ NOT NULL
);

-- Transactional outbox: written in the same DB transaction as the business change,
-- published to Kafka asynchronously by the OutboxRelay.
CREATE TABLE outbox_events (
    id             UUID        PRIMARY KEY,
    aggregate_type VARCHAR(40) NOT NULL,
    aggregate_id   UUID        NOT NULL,
    event_type     VARCHAR(60) NOT NULL,
    payload        TEXT        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    published_at   TIMESTAMPTZ
);

CREATE INDEX ix_outbox_unpublished ON outbox_events (created_at) WHERE published_at IS NULL;
