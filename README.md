# Payment Ledger Service

[![CI](https://github.com/vaidikT/payment-ledger-service/actions/workflows/ci.yml/badge.svg)](https://github.com/vaidikT/payment-ledger-service/actions/workflows/ci.yml)

A double-entry payment ledger built with **Java 21** and **Spring Boot 3**.
Every money movement writes one DEBIT and one CREDIT entry, so balances always add up.
Retries are safe, concurrent transfers can't overdraw or deadlock, and every transfer is published to Kafka.

## Features

- [x] Accounts in multiple currencies, with a settlement account per currency
- [x] Double-entry posting: every movement is one DEBIT plus one equal CREDIT, append-only
- [x] Deposits, transfers and reversals
- [x] **Idempotency keys** on every write endpoint so clients can retry safely
- [x] Deadlock-free pessimistic locking for concurrent transfers
- [x] **Transactional outbox** publishing transfer events to **Kafka**
- [x] Reconciliation endpoints that prove the ledger adds up to zero
- [x] RFC 7807 error responses with stable error codes, OpenAPI docs, Prometheus metrics
- [x] Integration tests against real PostgreSQL and Kafka with **Testcontainers**
- [x] One-command local stack with **Docker Compose**, smoke-tested in CI

## Run it

Needs Docker only:

```bash
docker compose up --build
```

This starts PostgreSQL, Kafka and the service. Open http://localhost:8080/swagger-ui.html.
Kafka is reachable from your machine on `localhost:9094`.

To run the service from your IDE instead, start only the dependencies and run `LedgerApplication`:

```bash
docker compose up -d postgres kafka
KAFKA_BOOTSTRAP_SERVERS=localhost:9094 mvn spring-boot:run
```

## Tests

```bash
mvn verify
```

- **Unit tests** (`*Test`): domain rules, posting, idempotency and the outbox relay, with no infrastructure.
- **Integration tests** (`*IT`): the full app over HTTP against real PostgreSQL and Kafka containers
  (Testcontainers, needs Docker). They cover what mocks can't prove:
  - 40 opposing transfers between two accounts at once finish with no deadlock and no money lost
  - 10 concurrent withdrawals of 30 from a balance of 100: exactly 3 succeed, the account never goes negative
  - the same `Idempotency-Key` sent 8 times at once creates exactly one deposit
  - deposits and transfers arrive on the Kafka topic with the right key, headers and payload
- **CI** runs both on every push, then starts the Docker Compose stack and smoke-tests the running service.

## What happens in one transfer

Everything below runs in **one database transaction**: it all commits, or none of it does.

```
POST /api/v1/transfers   (Idempotency-Key: 7f3c…)
  1. Seen this key before?  same body → return the stored result (200, Idempotent-Replayed: true)
                            different body → 422 IDEMPOTENCY_KEY_REUSED
  2. Lock both accounts     SELECT … FOR UPDATE, always in ascending id order → no deadlocks
  3. Insert transfer + key  key is flushed now, so a racing duplicate fails before money moves
  4. Post the ledger        DEBIT source, CREDIT destination, update cached balances
  5. Append outbox event    same transaction; the relay publishes it to Kafka afterwards
```

## Design decisions

- **Idempotency.** Each write stores a SHA-256 fingerprint of the request next to its key, so a real retry
  gets the original answer and an accidental key reuse is rejected instead of silently returning the
  wrong transfer.
- **Locking.** Pessimistic row locks taken in a fixed order (by account id) make concurrent transfers
  safe without deadlocks. `@Version` on accounts is a second safety net.
- **Transactional outbox.** Sending to Kafka inside the business transaction could lose messages or
  publish ones that were rolled back. Instead the event is written to `outbox_events` in the same
  transaction, and `OutboxRelay` publishes it. Several instances can run the relay at once
  (`FOR UPDATE SKIP LOCKED`). Delivery is at-least-once, so consumers deduplicate on the `eventId` header.
- **Reversals, not edits.** A mistake is fixed by a new `REVERSAL` transfer that moves the money back.
  The original transfer is marked `REVERSED`, and its ledger entries are never touched.
- **Known trade-off.** Every deposit in a currency locks that currency's settlement account, so deposits
  in one currency are serialised. Fine at this scale; a high-volume system would shard settlement accounts.

## How the ledger stays correct

| Rule | Where it is enforced |
|---|---|
| Every movement is one debit and one equal credit | `LedgerPostingService` |
| Customer accounts can never go below zero | `Account.debit()` **and** a database `CHECK` constraint |
| Ledger entries are never changed or deleted | `@Immutable` entity, no setters |
| Posting only happens inside the caller's transaction | `@Transactional(propagation = MANDATORY)` |
| A transfer can be reversed at most once | Row lock on the transfer **and** a unique index on `reversal_of` |
| A retried request never moves money twice | Idempotency-Key primary key in `idempotency_keys` |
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
| `POST` | `/api/v1/deposits` | Deposit into an account (needs `Idempotency-Key`) |
| `POST` | `/api/v1/transfers` | Transfer between accounts (needs `Idempotency-Key`) |
| `POST` | `/api/v1/transfers/{id}/reversal` | Reverse a deposit or transfer (needs `Idempotency-Key`) |
| `GET` | `/api/v1/transfers/{id}` | A transfer with its debit and credit entries |

Example:

```bash
curl -X POST localhost:8080/api/v1/transfers \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: 5d1b4c2e-transfer-001' \
  -d '{"sourceAccountId":"…","destinationAccountId":"…","amount":"499.99","currency":"INR","reference":"Dinner split"}'
```

Events are published to the `ledger.transfers` Kafka topic (`DepositCompleted`, `TransferCompleted`,
`TransferReversed`), keyed by transfer id, with `eventId` and `eventType` headers.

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
