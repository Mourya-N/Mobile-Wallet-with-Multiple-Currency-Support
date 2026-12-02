-- NOVAPAY Initial Schema Migration

CREATE TABLE roles (
    id UUID PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    description VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE users (
    id UUID PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    phone_number VARCHAR(30),
    preferred_currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    profile_photo_url VARCHAR(500),
    theme_preference VARCHAR(20) NOT NULL DEFAULT 'light',
    notification_email_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    notification_inapp_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    email_verified BOOLEAN NOT NULL DEFAULT FALSE,
    mfa_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    failed_login_attempts INT NOT NULL DEFAULT 0,
    locked_until TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_status ON users(status);

CREATE TABLE user_roles (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    family_id UUID NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    replaced_by_token_hash VARCHAR(255),
    user_agent VARCHAR(500),
    ip_address VARCHAR(64),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens(user_id);
CREATE INDEX idx_refresh_tokens_family_id ON refresh_tokens(family_id);

CREATE TABLE password_reset_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE email_verification_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE mfa_secrets (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    encrypted_secret VARCHAR(500) NOT NULL,
    verified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

-- Ledger Accounts & Double-Entry Accounting
CREATE TABLE ledger_accounts (
    id UUID PRIMARY KEY,
    account_code VARCHAR(100) NOT NULL UNIQUE,
    account_type VARCHAR(50) NOT NULL, -- USER_WALLET_LIABILITY, USER_WALLET_PENDING, PLATFORM_CASH, PLATFORM_FEE_REVENUE, FX_CLEARING
    owner_user_id UUID REFERENCES users(id),
    currency VARCHAR(3) NOT NULL,
    name VARCHAR(150) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ledger_accounts_owner_currency ON ledger_accounts(owner_user_id, currency);
CREATE INDEX idx_ledger_accounts_type_currency ON ledger_accounts(account_type, currency);

CREATE TABLE wallets (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    currency VARCHAR(3) NOT NULL,
    available_ledger_account_id UUID NOT NULL UNIQUE REFERENCES ledger_accounts(id),
    pending_ledger_account_id UUID NOT NULL UNIQUE REFERENCES ledger_accounts(id),
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_wallets_user_currency UNIQUE (user_id, currency)
);

CREATE INDEX idx_wallets_user_id ON wallets(user_id);

CREATE TABLE journal_transactions (
    id UUID PRIMARY KEY,
    reference VARCHAR(100) NOT NULL UNIQUE,
    transaction_type VARCHAR(50) NOT NULL,
    description VARCHAR(500),
    reversal_of_id UUID REFERENCES journal_transactions(id),
    created_by_user_id UUID REFERENCES users(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_journal_tx_reference ON journal_transactions(reference);
CREATE INDEX idx_journal_tx_created_at ON journal_transactions(created_at);

CREATE TABLE journal_entries (
    id UUID PRIMARY KEY,
    journal_transaction_id UUID NOT NULL REFERENCES journal_transactions(id),
    ledger_account_id UUID NOT NULL REFERENCES ledger_accounts(id),
    currency VARCHAR(3) NOT NULL,
    direction VARCHAR(10) NOT NULL CHECK (direction IN ('DEBIT', 'CREDIT')),
    amount NUMERIC(19, 4) NOT NULL CHECK (amount > 0),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_journal_entries_account ON journal_entries(ledger_account_id);
CREATE INDEX idx_journal_entries_tx ON journal_entries(journal_transaction_id);

-- Unified Financial Transactions
CREATE TABLE financial_transactions (
    id UUID PRIMARY KEY,
    reference VARCHAR(100) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id),
    counterparty_user_id UUID REFERENCES users(id),
    wallet_id UUID NOT NULL REFERENCES wallets(id),
    transaction_type VARCHAR(40) NOT NULL, -- DEPOSIT, WITHDRAWAL, TRANSFER_OUT, TRANSFER_IN, EXCHANGE_OUT, EXCHANGE_IN, REVERSAL
    direction VARCHAR(10) NOT NULL CHECK (direction IN ('CREDIT', 'DEBIT')),
    currency VARCHAR(3) NOT NULL,
    amount NUMERIC(19, 4) NOT NULL,
    fee_amount NUMERIC(19, 4) NOT NULL DEFAULT 0,
    net_amount NUMERIC(19, 4) NOT NULL,
    status VARCHAR(30) NOT NULL, -- PENDING, PROCESSING, COMPLETED, FAILED, REVERSED
    description VARCHAR(500),
    journal_transaction_id UUID REFERENCES journal_transactions(id),
    metadata_json TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_fin_tx_user_created ON financial_transactions(user_id, created_at DESC);
CREATE INDEX idx_fin_tx_wallet ON financial_transactions(wallet_id);
CREATE INDEX idx_fin_tx_status ON financial_transactions(status);
CREATE INDEX idx_fin_tx_type ON financial_transactions(transaction_type);

-- Payment Methods & Beneficiaries
CREATE TABLE payment_methods (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    method_type VARCHAR(30) NOT NULL, -- CARD, BANK_ACCOUNT, UPI
    provider_name VARCHAR(100) NOT NULL,
    masked_identifier VARCHAR(100) NOT NULL,
    last4 VARCHAR(4),
    expiry_month INT,
    expiry_year INT,
    holder_name VARCHAR(150) NOT NULL,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_payment_methods_user ON payment_methods(user_id);

CREATE TABLE beneficiaries (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    beneficiary_user_id UUID REFERENCES users(id),
    name VARCHAR(150) NOT NULL,
    email VARCHAR(255) NOT NULL,
    nickname VARCHAR(100),
    preferred_currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    bank_account_masked VARCHAR(100),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_beneficiaries_user ON beneficiaries(user_id);

-- Deposits, Withdrawals, Transfers
CREATE TABLE deposits (
    id UUID PRIMARY KEY,
    reference VARCHAR(100) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id),
    wallet_id UUID NOT NULL REFERENCES wallets(id),
    payment_method_id UUID REFERENCES payment_methods(id),
    currency VARCHAR(3) NOT NULL,
    amount NUMERIC(19, 4) NOT NULL,
    fee_amount NUMERIC(19, 4) NOT NULL DEFAULT 0,
    provider VARCHAR(40) NOT NULL, -- RAZORPAY_SANDBOX, DEV_SIMULATOR
    external_order_id VARCHAR(150) UNIQUE,
    external_payment_id VARCHAR(150) UNIQUE,
    status VARCHAR(30) NOT NULL, -- CREATED, PENDING, COMPLETED, FAILED
    failure_reason VARCHAR(500),
    journal_transaction_id UUID REFERENCES journal_transactions(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_deposits_user ON deposits(user_id, created_at DESC);

CREATE TABLE withdrawals (
    id UUID PRIMARY KEY,
    reference VARCHAR(100) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id),
    wallet_id UUID NOT NULL REFERENCES wallets(id),
    payment_method_id UUID REFERENCES payment_methods(id),
    destination_summary VARCHAR(255) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    amount NUMERIC(19, 4) NOT NULL,
    fee_amount NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_debit_amount NUMERIC(19, 4) NOT NULL,
    status VARCHAR(30) NOT NULL, -- PENDING, PROCESSING, COMPLETED, FAILED, REVERSED
    failure_reason VARCHAR(500),
    reserve_journal_tx_id UUID REFERENCES journal_transactions(id),
    settlement_journal_tx_id UUID REFERENCES journal_transactions(id),
    reversal_journal_tx_id UUID REFERENCES journal_transactions(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_withdrawals_user ON withdrawals(user_id, created_at DESC);
CREATE INDEX idx_withdrawals_status ON withdrawals(status);

CREATE TABLE transfers (
    id UUID PRIMARY KEY,
    reference VARCHAR(100) NOT NULL UNIQUE,
    sender_user_id UUID NOT NULL REFERENCES users(id),
    recipient_user_id UUID NOT NULL REFERENCES users(id),
    sender_wallet_id UUID NOT NULL REFERENCES wallets(id),
    recipient_wallet_id UUID NOT NULL REFERENCES wallets(id),
    currency VARCHAR(3) NOT NULL,
    amount NUMERIC(19, 4) NOT NULL,
    fee_amount NUMERIC(19, 4) NOT NULL DEFAULT 0,
    description VARCHAR(500),
    status VARCHAR(30) NOT NULL,
    journal_transaction_id UUID REFERENCES journal_transactions(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_transfers_sender ON transfers(sender_user_id, created_at DESC);
CREATE INDEX idx_transfers_recipient ON transfers(recipient_user_id, created_at DESC);

-- Exchange Rates, Quotes, Conversions
CREATE TABLE exchange_rates (
    id UUID PRIMARY KEY,
    base_currency VARCHAR(3) NOT NULL,
    target_currency VARCHAR(3) NOT NULL,
    rate NUMERIC(19, 8) NOT NULL,
    source VARCHAR(50) NOT NULL, -- FIXER, DEV_FALLBACK, ADMIN_OVERRIDE
    fetched_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_exchange_rate_pair UNIQUE (base_currency, target_currency)
);

CREATE TABLE exchange_quotes (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    source_currency VARCHAR(3) NOT NULL,
    target_currency VARCHAR(3) NOT NULL,
    source_amount NUMERIC(19, 4) NOT NULL,
    exchange_rate NUMERIC(19, 8) NOT NULL,
    fee_amount NUMERIC(19, 4) NOT NULL,
    net_source_amount NUMERIC(19, 4) NOT NULL,
    target_amount NUMERIC(19, 4) NOT NULL,
    rate_source VARCHAR(50) NOT NULL,
    status VARCHAR(30) NOT NULL, -- ACTIVE, EXECUTED, EXPIRED
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_exchange_quotes_user ON exchange_quotes(user_id);

CREATE TABLE exchange_conversions (
    id UUID PRIMARY KEY,
    reference VARCHAR(100) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id),
    quote_id UUID NOT NULL UNIQUE REFERENCES exchange_quotes(id),
    source_wallet_id UUID NOT NULL REFERENCES wallets(id),
    target_wallet_id UUID NOT NULL REFERENCES wallets(id),
    source_currency VARCHAR(3) NOT NULL,
    target_currency VARCHAR(3) NOT NULL,
    source_amount NUMERIC(19, 4) NOT NULL,
    fee_amount NUMERIC(19, 4) NOT NULL,
    exchange_rate NUMERIC(19, 8) NOT NULL,
    target_amount NUMERIC(19, 4) NOT NULL,
    status VARCHAR(30) NOT NULL,
    source_journal_tx_id UUID REFERENCES journal_transactions(id),
    target_journal_tx_id UUID REFERENCES journal_transactions(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_exchange_conversions_user ON exchange_conversions(user_id, created_at DESC);

-- Idempotency, Webhooks, Notifications, Audit, Config, Outbox
CREATE TABLE idempotency_records (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    idempotency_key VARCHAR(150) NOT NULL,
    operation VARCHAR(80) NOT NULL,
    request_fingerprint VARCHAR(128) NOT NULL,
    status VARCHAR(30) NOT NULL, -- IN_PROGRESS, COMPLETED, FAILED
    response_status INT,
    response_body TEXT,
    transaction_reference VARCHAR(100),
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_idempotency_scope UNIQUE (user_id, operation, idempotency_key)
);

CREATE TABLE payment_webhook_events (
    id UUID PRIMARY KEY,
    provider VARCHAR(40) NOT NULL,
    event_id VARCHAR(150) NOT NULL UNIQUE,
    event_type VARCHAR(100) NOT NULL,
    payload TEXT NOT NULL,
    signature_valid BOOLEAN NOT NULL,
    processing_status VARCHAR(30) NOT NULL, -- RECEIVED, PROCESSED, IGNORED, FAILED
    error_message VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category VARCHAR(40) NOT NULL, -- TRANSACTION, SECURITY, PAYMENT, SYSTEM
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    reference_id VARCHAR(100),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_notifications_user_read ON notifications(user_id, is_read, created_at DESC);

CREATE TABLE audit_logs (
    id UUID PRIMARY KEY,
    actor_user_id UUID REFERENCES users(id),
    actor_email VARCHAR(255),
    action VARCHAR(100) NOT NULL,
    resource_type VARCHAR(80),
    resource_id VARCHAR(100),
    status VARCHAR(30) NOT NULL,
    ip_address VARCHAR(64),
    details TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_created ON audit_logs(created_at DESC);
CREATE INDEX idx_audit_logs_actor ON audit_logs(actor_user_id);

CREATE TABLE system_configs (
    config_key VARCHAR(100) PRIMARY KEY,
    config_value VARCHAR(500) NOT NULL,
    description VARCHAR(500),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    aggregate_type VARCHAR(80) NOT NULL,
    aggregate_id VARCHAR(100) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    topic VARCHAR(100) NOT NULL,
    payload TEXT NOT NULL,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    retry_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    published_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_outbox_unpublished ON outbox_events(published, created_at);
