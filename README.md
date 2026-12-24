# Payment Ledger Service

A double-entry payment ledger built with **Java 21** and **Spring Boot 3**.
Every money movement writes one DEBIT and one CREDIT entry, so balances always add up.

> 🚧 Work in progress: accounts and the double-entry ledger are done; transfers come next.

## Features

- [x] Accounts in multiple currencies, with a settlement account per currency
- [x] Double-entry posting: every movement is one DEBIT plus one equal CREDIT, append-only
- [x] Reconciliation endpoints that prove the ledger adds up to zero
- [x] RFC 7807 error responses with stable error codes, OpenAPI docs, Prometheus metrics
- [ ] Deposits, transfers and reversals
- [ ] **Idempotency keys** on every write endpoint so clients can retry safely
- [ ] Deadlock-free pessimistic locking for concurrent transfers
- [ ] **Transactional outbox** publishing transfer events to **Kafka**
- [ ] Integration tests with **Testcontainers** (PostgreSQL + Kafka), Docker Compose

## How the ledger stays correct

| Rule | Where it is enforced |
|---|---|
| Every movement is one debit and one equal credit | `LedgerPostingService` |
| Customer accounts can never go below zero | `Account.debit()` **and** a database `CHECK` constraint |
| Ledger entries are never changed or deleted | `@Immutable` entity, no setters |
| Posting only happens inside the caller's transaction | `@Transactional(propagation = MANDATORY)` |
| All entries in a currency sum to zero | `GET /api/v1/ledger/reconciliation` |
| An account's cached balance equals its entries | `GET /api/v1/accounts/{id}/reconciliation` |

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/api/v1/accounts` | Open a customer account |
| `GET` | `/api/v1/accounts/{id}` | Account details and balance |
| `GET` | `/api/v1/accounts` | List accounts (paged) |
| `POST` | `/api/v1/accounts/{id}/freeze` | Freeze an account |
| `POST` | `/api/v1/accounts/{id}/unfreeze` | Unfreeze an account |
| `GET` | `/api/v1/accounts/{id}/entries` | Account statement (paged ledger entries) |
| `GET` | `/api/v1/accounts/{id}/reconciliation` | Cached balance vs. ledger balance |
| `GET` | `/api/v1/ledger/reconciliation?currency=INR` | Zero-sum check for a currency |

Full interactive docs at `/swagger-ui.html` once the service is running.

## Tech stack

Java 21 · Spring Boot 3.5 · Spring Data JPA · PostgreSQL · Flyway · Spring Kafka ·
springdoc-openapi · Micrometer/Prometheus · JUnit 5 · Testcontainers · GitHub Actions

## Project layout

```
src/main/java/io/github/vaidikt/ledger
├── account/       accounts: domain, application service, REST API
├── transfer/      deposits, transfers, reversals
├── ledger/        double-entry posting and ledger entries
├── idempotency/   Idempotency-Key handling
├── outbox/        transactional outbox → Kafka relay
└── shared/        money type, error handling, config
```

## License

MIT
