-- NOVAPAY Seed Defaults: Roles, System Ledger Accounts, Config, Exchange Rates

INSERT INTO roles (id, name, description) VALUES
    ('11111111-1111-1111-1111-111111111101', 'ROLE_USER', 'Standard NOVAPAY wallet user'),
    ('11111111-1111-1111-1111-111111111102', 'ROLE_ADMIN', 'Platform administrator with governance and reconciliation access');

-- Platform System Ledger Accounts for supported currencies (USD, EUR, GBP, INR, JPY)
INSERT INTO ledger_accounts (id, account_code, account_type, owner_user_id, currency, name) VALUES
    ('22222222-2222-2222-2222-222222220101', 'SYS_CASH_USD', 'PLATFORM_CASH', NULL, 'USD', 'Platform Cash Settlement USD'),
    ('22222222-2222-2222-2222-222222220102', 'SYS_CASH_EUR', 'PLATFORM_CASH', NULL, 'EUR', 'Platform Cash Settlement EUR'),
    ('22222222-2222-2222-2222-222222220103', 'SYS_CASH_GBP', 'PLATFORM_CASH', NULL, 'GBP', 'Platform Cash Settlement GBP'),
    ('22222222-2222-2222-2222-222222220104', 'SYS_CASH_INR', 'PLATFORM_CASH', NULL, 'INR', 'Platform Cash Settlement INR'),
    ('22222222-2222-2222-2222-222222220105', 'SYS_CASH_JPY', 'PLATFORM_CASH', NULL, 'JPY', 'Platform Cash Settlement JPY'),

    ('22222222-2222-2222-2222-222222220201', 'SYS_FEE_USD', 'PLATFORM_FEE_REVENUE', NULL, 'USD', 'Platform Fee Revenue USD'),
    ('22222222-2222-2222-2222-222222220202', 'SYS_FEE_EUR', 'PLATFORM_FEE_REVENUE', NULL, 'EUR', 'Platform Fee Revenue EUR'),
    ('22222222-2222-2222-2222-222222220203', 'SYS_FEE_GBP', 'PLATFORM_FEE_REVENUE', NULL, 'GBP', 'Platform Fee Revenue GBP'),
    ('22222222-2222-2222-2222-222222220204', 'SYS_FEE_INR', 'PLATFORM_FEE_REVENUE', NULL, 'INR', 'Platform Fee Revenue INR'),
    ('22222222-2222-2222-2222-222222220205', 'SYS_FEE_JPY', 'PLATFORM_FEE_REVENUE', NULL, 'JPY', 'Platform Fee Revenue JPY'),

    ('22222222-2222-2222-2222-222222220301', 'SYS_FX_USD', 'FX_CLEARING', NULL, 'USD', 'Currency Exchange Clearing USD'),
    ('22222222-2222-2222-2222-222222220302', 'SYS_FX_EUR', 'FX_CLEARING', NULL, 'EUR', 'Currency Exchange Clearing EUR'),
    ('22222222-2222-2222-2222-222222220303', 'SYS_FX_GBP', 'FX_CLEARING', NULL, 'GBP', 'Currency Exchange Clearing GBP'),
    ('22222222-2222-2222-2222-222222220304', 'SYS_FX_INR', 'FX_CLEARING', NULL, 'INR', 'Currency Exchange Clearing INR'),
    ('22222222-2222-2222-2222-222222220305', 'SYS_FX_JPY', 'FX_CLEARING', NULL, 'JPY', 'Currency Exchange Clearing JPY');

-- Default System Configuration (Fees & Limits in USD equivalent / percentage)
INSERT INTO system_configs (config_key, config_value, description) VALUES
    ('FX_FEE_PERCENT', '0.0050', 'Currency conversion fee rate (0.50%)'),
    ('WITHDRAWAL_FEE_PERCENT', '0.0025', 'Withdrawal processing fee rate (0.25%)'),
    ('MAX_DEPOSIT_USD_EQUIV', '50000.0000', 'Maximum single deposit in USD equivalent'),
    ('MAX_WITHDRAWAL_USD_EQUIV', '25000.0000', 'Maximum single withdrawal in USD equivalent'),
    ('MAX_TRANSFER_USD_EQUIV', '25000.0000', 'Maximum single P2P transfer in USD equivalent'),
    ('DAILY_TRANSFER_LIMIT_USD_EQUIV', '50000.0000', 'Daily P2P transfer limit in USD equivalent'),
    ('DAILY_WITHDRAWAL_LIMIT_USD_EQUIV', '30000.0000', 'Daily withdrawal limit in USD equivalent'),
    ('FX_QUOTE_TTL_SECONDS', '120', 'Exchange quote validity in seconds');

-- Initial Development Fallback Exchange Rates (Base USD)
INSERT INTO exchange_rates (id, base_currency, target_currency, rate, source) VALUES
    ('33333333-3333-3333-3333-333333330001', 'USD', 'USD', 1.00000000, 'DEV_FALLBACK'),
    ('33333333-3333-3333-3333-333333330002', 'USD', 'EUR', 0.92000000, 'DEV_FALLBACK'),
    ('33333333-3333-3333-3333-333333330003', 'USD', 'GBP', 0.79000000, 'DEV_FALLBACK'),
    ('33333333-3333-3333-3333-333333330004', 'USD', 'INR', 83.50000000, 'DEV_FALLBACK'),
    ('33333333-3333-3333-3333-333333330005', 'USD', 'JPY', 154.00000000, 'DEV_FALLBACK');
