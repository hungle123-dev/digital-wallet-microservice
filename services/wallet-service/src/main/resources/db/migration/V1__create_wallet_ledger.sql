-- Money core. Amounts are integers in the smallest unit of their currency.

CREATE TABLE wallets (
    id                UUID PRIMARY KEY,
    user_id           UUID        NOT NULL,
    currency          CHAR(3)     NOT NULL,
    status            VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'FROZEN')),
    available_balance BIGINT      NOT NULL DEFAULT 0 CHECK (available_balance >= 0),
    held_balance      BIGINT      NOT NULL DEFAULT 0 CHECK (held_balance >= 0),
    created_at        TIMESTAMPTZ NOT NULL,
    updated_at        TIMESTAMPTZ NOT NULL,
    UNIQUE (user_id, currency),
    UNIQUE (id, currency)
);

CREATE TABLE ledger_accounts (
    id        UUID PRIMARY KEY,
    wallet_id UUID,
    type      VARCHAR(32) NOT NULL
        CHECK (type IN ('USER_AVAILABLE', 'USER_HELD', 'GATEWAY_CLEARING')),
    currency  CHAR(3)     NOT NULL,
    CHECK ((type = 'GATEWAY_CLEARING') = (wallet_id IS NULL)),
    UNIQUE NULLS NOT DISTINCT (wallet_id, type, currency),
    FOREIGN KEY (wallet_id, currency) REFERENCES wallets (id, currency)
);

CREATE TABLE ledger_transactions (
    id           UUID PRIMARY KEY,
    type         VARCHAR(32) NOT NULL,
    reference_id UUID        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL,
    UNIQUE (type, reference_id)
);

CREATE TABLE ledger_entries (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transaction_id UUID       NOT NULL REFERENCES ledger_transactions (id),
    account_id     UUID       NOT NULL REFERENCES ledger_accounts (id),
    direction      VARCHAR(6) NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount         BIGINT     NOT NULL CHECK (amount > 0),
    balance_after  BIGINT     CHECK (balance_after >= 0)
);
CREATE INDEX ix_entries_transaction ON ledger_entries (transaction_id);
CREATE INDEX ix_entries_account ON ledger_entries (account_id, id DESC);

COMMENT ON COLUMN ledger_entries.balance_after IS 'NULL for system accounts';

CREATE TABLE transfers (
    id             UUID PRIMARY KEY,
    from_wallet_id UUID        NOT NULL REFERENCES wallets (id),
    to_wallet_id   UUID        NOT NULL REFERENCES wallets (id),
    amount         BIGINT      NOT NULL CHECK (amount > 0),
    currency       CHAR(3)     NOT NULL,
    note           VARCHAR(140),
    status         VARCHAR(16) NOT NULL CHECK (status IN ('COMPLETED', 'REVERSED')),
    step_up_jti    UUID UNIQUE,
    business_date  DATE        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    CHECK (from_wallet_id <> to_wallet_id)
);
CREATE INDEX ix_transfers_daily ON transfers (from_wallet_id, business_date);

COMMENT ON COLUMN transfers.step_up_jti IS 'NULL only for transfers made before step-up existed';

CREATE TABLE holds (
    id             UUID PRIMARY KEY,
    wallet_id      UUID        NOT NULL REFERENCES wallets (id),
    payment_id     UUID        NOT NULL UNIQUE,
    amount         BIGINT      NOT NULL CHECK (amount > 0),
    currency       CHAR(3)     NOT NULL,
    status         VARCHAR(16) NOT NULL
        CHECK (status IN ('ACTIVE', 'CAPTURED', 'RELEASED', 'REJECTED')),
    rejection_code VARCHAR(32),
    business_date  DATE        NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL,
    updated_at     TIMESTAMPTZ NOT NULL,
    CHECK ((status = 'REJECTED') = (rejection_code IS NOT NULL))
);
CREATE INDEX ix_holds_daily ON holds (wallet_id, business_date);

CREATE TABLE idempotency_keys (
    user_id       UUID        NOT NULL,
    operation     VARCHAR(32) NOT NULL,
    idem_key      VARCHAR(64) NOT NULL,
    request_hash  CHAR(64)    NOT NULL,
    resource_id   UUID        NOT NULL,
    response_body JSONB       NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, operation, idem_key)
);

CREATE TABLE outbox_events (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id     UUID         NOT NULL UNIQUE,
    topic        VARCHAR(100) NOT NULL,
    message_key  VARCHAR(64)  NOT NULL,
    headers      JSONB        NOT NULL DEFAULT '{}',
    payload      JSONB        NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ
);
CREATE INDEX ix_outbox_pending ON outbox_events (id) WHERE published_at IS NULL;

CREATE TABLE inbox_events (
    consumer     VARCHAR(64) NOT NULL,
    event_id     UUID        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (consumer, event_id)
);

INSERT INTO ledger_accounts (id, wallet_id, type, currency)
VALUES (gen_random_uuid(), NULL, 'GATEWAY_CLEARING', 'VND');

-- INV-4: the ledger is append-only, even for the schema owner.
CREATE FUNCTION reject_ledger_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% on % is not allowed: the ledger is append-only', TG_OP, TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END
$$;

CREATE TRIGGER ledger_transactions_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON ledger_transactions
    FOR EACH STATEMENT EXECUTE FUNCTION reject_ledger_change();
CREATE TRIGGER ledger_entries_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON ledger_entries
    FOR EACH STATEMENT EXECUTE FUNCTION reject_ledger_change();

-- INV-1: checked at commit, once every entry of the transaction has been written.
CREATE FUNCTION require_balanced_transaction(checked_id UUID) RETURNS void LANGUAGE plpgsql AS $$
DECLARE
    entry_count    BIGINT;
    currency_count BIGINT;
    difference     NUMERIC;
BEGIN
    SELECT count(*),
           count(DISTINCT a.currency),
           sum(CASE e.direction WHEN 'DEBIT' THEN e.amount ELSE -e.amount END)
    INTO entry_count, currency_count, difference
    FROM ledger_entries e
    JOIN ledger_accounts a ON a.id = e.account_id
    WHERE e.transaction_id = checked_id;

    IF entry_count < 2 OR currency_count <> 1 OR difference <> 0 THEN
        RAISE EXCEPTION 'ledger transaction % is not balanced', checked_id
            USING ERRCODE = 'check_violation';
    END IF;
END
$$;

CREATE FUNCTION check_new_transaction() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM require_balanced_transaction(NEW.id);
    RETURN NULL;
END
$$;

CREATE FUNCTION check_new_entry() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM require_balanced_transaction(NEW.transaction_id);
    RETURN NULL;
END
$$;

CREATE CONSTRAINT TRIGGER ledger_transactions_balanced
    AFTER INSERT ON ledger_transactions DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_new_transaction();
CREATE CONSTRAINT TRIGGER ledger_entries_balanced
    AFTER INSERT ON ledger_entries DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_new_entry();

-- The runtime account gets only what the service uses today; later migrations grant more.
GRANT SELECT, INSERT ON
    wallets, ledger_accounts, ledger_transactions, ledger_entries, transfers, idempotency_keys,
    outbox_events
    TO "${runtime_user}";
GRANT SELECT ON holds TO "${runtime_user}";
GRANT UPDATE (available_balance, held_balance, updated_at) ON wallets TO "${runtime_user}";
GRANT UPDATE (response_body) ON idempotency_keys TO "${runtime_user}";
