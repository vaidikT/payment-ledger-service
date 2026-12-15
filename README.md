# Payment Ledger Service

A double-entry payment ledger built with **Java 21** and **Spring Boot 3**.
Every money movement writes one DEBIT and one CREDIT entry, so balances always add up.

> 🚧 Work in progress — the core domain modules are being added next.

## Planned features

- Accounts in multiple currencies with a settlement account per currency
- Deposits, transfers and reversals with a full, append-only ledger
- **Idempotency keys** on every write endpoint so clients can retry safely
- Deadlock-free pessimistic locking for concurrent transfers
- **Transactional outbox** publishing transfer events to **Kafka**
- RFC 7807 error responses, OpenAPI docs, Prometheus metrics
- Integration tests with **Testcontainers** (PostgreSQL + Kafka)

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
