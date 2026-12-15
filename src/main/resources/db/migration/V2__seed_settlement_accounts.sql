-- Settlement accounts are the counterparty for deposits (money entering the ledger).
-- Their balance goes negative as customers deposit, so the sum of all balances
-- per currency is always exactly zero.
INSERT INTO accounts (id, owner_name, currency, type, status, balance, version, created_at) VALUES
    ('00000000-0000-0000-0000-000000000356', 'Settlement INR', 'INR', 'SYSTEM', 'ACTIVE', 0, 0, now()),
    ('00000000-0000-0000-0000-000000000840', 'Settlement USD', 'USD', 'SYSTEM', 'ACTIVE', 0, 0, now()),
    ('00000000-0000-0000-0000-000000000978', 'Settlement EUR', 'EUR', 'SYSTEM', 'ACTIVE', 0, 0, now()),
    ('00000000-0000-0000-0000-000000000826', 'Settlement GBP', 'GBP', 'SYSTEM', 'ACTIVE', 0, 0, now()),
    ('00000000-0000-0000-0000-000000000702', 'Settlement SGD', 'SGD', 'SYSTEM', 'ACTIVE', 0, 0, now());
