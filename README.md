# FinFlow — Transactional Payment Platform

![CI](https://github.com/catlin518/finflow/actions/workflows/ci.yml/badge.svg)

FinFlow is a Java-based backend payment platform designed to explore reliable financial transactions, concurrency control, idempotent payment processing, and database consistency.

The project focuses on building a reliable payment engine using Spring Boot and PostgreSQL, supported by automated testing, containerisation, and continuous integration.

## Key Features

- **Wallet Management** — Manage digital wallets and account balances.
- **Payment Processing** — Execute wallet-to-wallet transfers with balance validation.
- **Transactional Consistency** — Use Spring-managed database transactions to ensure atomic debit and credit operations.
- **Concurrency Control** — Apply pessimistic database locking and consistent lock ordering to prevent concurrent overdrafts and reduce deadlock risk.
- **Idempotent Payments** — Prevent duplicate payment processing using idempotency keys and database-level unique constraints.
- **Exception Handling** — Centralised exception handling for payment and wallet operations.
- **Automated Testing** — Unit tests, MockMvc API tests, and integration tests backed by real PostgreSQL instances.
- **Containerisation** — Docker and Docker Compose for reproducible local environments.

## System Architecture

```mermaid
flowchart TD
    Client[API Client]
    Client --> PC[Payment Controller]
    Client --> WC[Wallet Controller]
    PC --> PS[Payment Service]
    PS --> PTS[Payment Transaction Service]
    WC --> WS[Wallet Service]
    PS --> PR[Payment Repository]
    PTS --> PR
    PTS --> WR[Wallet Repository]
    WS --> WR
    PR --> DB[(PostgreSQL)]
    WR --> DB
```

## Payment Flow

### Request lifecycle

How a `POST /payments` request moves through the layers:

```mermaid
sequenceDiagram
    autonumber
    actor Client
    participant PC as PaymentController
    participant PS as PaymentService<br/>(no transaction)
    participant PTS as PaymentTransactionService<br/>(@Transactional)
    participant DB as PostgreSQL

    Client->>PC: POST /payments<br/>Idempotency-Key header + JSON body
    PC->>PC: Map JSON to CreatePaymentRequest,<br/>build Payment (status = PENDING)
    PC->>PS: createPayment(payment)
    PS->>DB: findByIdempotencyKey(key)

    alt Key already used
        DB-->>PS: existing payment
        PS-->>PC: return existing payment (no new debit)
    else New key
        PS->>PTS: processPayment(payment)
        PTS->>DB: BEGIN
        PTS->>DB: SELECT wallet FOR UPDATE (lower ID first)
        PTS->>DB: SELECT wallet FOR UPDATE (higher ID second)
        PTS->>PTS: Check balance, debit sender, credit receiver,<br/>mark payment APPROVED
        PTS->>DB: INSERT payment, COMMIT
        alt Commit succeeds
            PTS-->>PS: approved payment
        else Same key committed by a concurrent request
            DB-->>PTS: unique constraint violation, ROLLBACK
            PTS-->>PS: DataIntegrityViolationException
            PS->>DB: findByIdempotencyKey(key)
            DB-->>PS: payment saved by the other request
        end
        PS-->>PC: payment
    end

    PC-->>Client: 201 Created + payment JSON
```

### Decision flow

Every check a payment passes through, and the response for each failure:

```mermaid
flowchart TD
    A([POST /payments]) --> B{Idempotency-Key<br/>header present?}
    B -- No --> E400a[400 Bad Request]
    B -- Yes --> C[Build Payment from DTO<br/>status = PENDING]
    C --> D{Key already<br/>in database?}
    D -- Yes --> D2{Same wallets<br/>and amount?}
    D2 -- Yes --> R1[201: return existing payment<br/>no second debit]
    D2 -- No --> E400b[400: key reused with<br/>different details]
    D -- No --> T[Begin transaction]
    T --> V{Wallet IDs and amount present,<br/>wallets different,<br/>amount greater than 0?}
    V -- No --> E400c[400 Bad Request<br/>rollback]
    V -- Yes --> L[Lock both wallets<br/>in ascending ID order]
    L --> W{Both wallets<br/>exist?}
    W -- No --> E404[404 Not Found<br/>rollback]
    W -- Yes --> BAL{Sender balance<br/>sufficient?}
    BAL -- No --> E400d[400 Insufficient balance<br/>rollback]
    BAL -- Yes --> M[Debit sender, credit receiver<br/>status = APPROVED]
    M --> S[Save payment and commit]
    S --> U{Unique constraint<br/>violation?}
    U -- No --> R2[201 Created]
    U -- Yes --> RB[Rollback, then look up the<br/>payment saved by the other request]
    RB --> D2
```

## Design Decisions

### Pessimistic locking over optimistic locking

Wallet rows are locked with `SELECT ... FOR UPDATE` (`@Lock(PESSIMISTIC_WRITE)`) for the duration of a transfer. Payments against the same wallet are a high-contention case: with optimistic locking (`@Version`), concurrent transfers would fail and need retry logic. Pessimistic locking makes them wait in turn, so the outcome is predictable: one transfer succeeds and the next one sees the updated balance.

### Consistent lock ordering

Both wallets are always locked in ascending ID order, regardless of which one is the sender. Without this, a transfer A→B and a simultaneous transfer B→A could each hold one lock while waiting for the other, causing a deadlock.

### Two service layers for idempotency

`PaymentService` is deliberately **not** transactional; `PaymentTransactionService` is. If two requests with the same idempotency key race past the initial lookup, the database unique constraint rejects the second insert, but only when its transaction commits. Keeping the outer layer outside the transaction lets it catch the `DataIntegrityViolationException` after the inner transaction has rolled back, look up the payment that won, and return it instead of failing.

### Idempotency key in a request header

The key is sent as an `Idempotency-Key` HTTP header rather than in the request body. It identifies the request, not the transfer itself, and this follows the convention used by payment APIs such as Stripe. The client generates the key before the first attempt and reuses it on retries.

### Request DTO instead of exposing the entity

The payment endpoint accepts a `CreatePaymentRequest` record containing only `fromWalletId`, `toWalletId`, and `amount`. Clients cannot set fields such as `status` or `id` (mass assignment), and the API contract stays independent of the database schema.

### `BigDecimal` for money

All amounts use `BigDecimal` to avoid floating-point rounding errors, and are compared with `compareTo` rather than `equals`, since `equals` also compares scale (`20.0` vs `20.00`).

## Technology Stack

| Category | Technology |
|---|---|
| Language | Java 21 |
| Backend | Spring Boot |
| Data Access | Spring Data JPA, Hibernate |
| Database | PostgreSQL 17 |
| Build Tool | Maven |
| Unit Testing | JUnit, Mockito |
| Integration Testing | Testcontainers |
| Containerisation | Docker, Docker Compose |
| Continuous Integration | GitHub Actions |

## Project Structure

```text
finflow/
├── src/
│   ├── main/
│   │   ├── java/com/finflow/finflow/
│   │   │   ├── payment/
│   │   │   │   ├── CreatePaymentRequest.java
│   │   │   │   ├── Payment.java
│   │   │   │   ├── PaymentStatus.java
│   │   │   │   ├── PaymentController.java
│   │   │   │   ├── PaymentService.java
│   │   │   │   ├── PaymentTransactionService.java
│   │   │   │   └── PaymentRepository.java
│   │   │   ├── wallet/
│   │   │   ├── exception/
│   │   │   └── FinflowApplication.java
│   │   └── resources/
│   └── test/
│       └── java/com/finflow/finflow/
│           ├── payment/
│           │   ├── PaymentServiceTest.java
│           │   ├── PaymentControllerTest.java
│           │   └── PaymentIntegrationTest.java
│           └── FinflowApplicationTests.java
├── .github/workflows/ci.yml
├── .env.example
├── .gitignore
├── .dockerignore
├── Dockerfile
├── compose.yaml
├── pom.xml
└── README.md
```

## Getting Started

### Prerequisites

- Java 21 or a compatible JDK
- Docker
- Docker Compose
- Git

### Environment Configuration

Create a local environment configuration file:

```bash
cp .env.example .env
```

Configure the database credentials in `.env`.

### Build the Application

```bash
./mvnw clean package -DskipTests
```

### Start the Application

```bash
docker compose up -d --build
```

The application is configured to run on:

```text
http://localhost:8080
```

Check container status:

```bash
docker compose ps
```

View application logs:

```bash
docker compose logs -f app
```

Stop the application:

```bash
docker compose down
```

## API Usage

| Method | Endpoint | Description | Success |
|---|---|---|---|
| `POST` | `/wallets` | Create a wallet | `201 Created` |
| `GET` | `/wallets/{id}` | Get a wallet and its balance | `200 OK` |
| `POST` | `/payments` | Transfer between two wallets (requires `Idempotency-Key` header) | `201 Created` |

### Example walkthrough

Create two wallets:

```bash
curl -i -X POST localhost:8080/wallets -H "Content-Type: application/json" \
  -d '{"userId":1,"balance":100.00,"currency":"GBP"}'

curl -i -X POST localhost:8080/wallets -H "Content-Type: application/json" \
  -d '{"userId":2,"balance":200.00,"currency":"GBP"}'
```

Transfer 20.00 from wallet 1 to wallet 2:

```bash
curl -i -X POST localhost:8080/payments -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-001" \
  -d '{"fromWalletId":1,"toWalletId":2,"amount":20.00}'
```

```json
{"fromWalletId":1,"toWalletId":2,"amount":20.00,"idempotencyKey":"demo-001","id":1,"status":"APPROVED", ...}
```

Send the same request again with the same key. The original payment is returned and no second debit happens:

```bash
curl -i localhost:8080/wallets/1
# balance: 80.00 (not 60.00)
```

### Error responses

| Situation | Status |
|---|---|
| Missing `Idempotency-Key` header | `400 Bad Request` |
| Insufficient balance, invalid amount, same source and destination wallet | `400 Bad Request` |
| Same idempotency key reused with different payment details | `400 Bad Request` |
| Wallet not found | `404 Not Found` |

## Testing

### Unit Testing

Mockito-based tests validate payment service behaviour, including:

- Existing idempotency key handling
- Duplicate request validation
- Invalid idempotency keys
- Database constraint violation recovery

### API Layer Testing

MockMvc tests (`@WebMvcTest`) verify the HTTP layer in isolation, with the service mocked:

- JSON request body is mapped to the DTO and converted to a `Payment` correctly
- `Idempotency-Key` header is required (`400` when missing)
- Exceptions are mapped to the correct status codes (`404`, `400`)
- Client-supplied fields such as `status` are ignored

### Integration Testing

Testcontainers provides real PostgreSQL instances to verify:

| Test Scenario | Expected Behaviour |
|---|---|
| Successful payment | Correct debit and credit |
| Insufficient balance | Payment rejected without balance changes |
| Concurrent overdraft | Only one eligible transfer succeeds |
| Concurrent duplicate requests | Same payment returned without duplicate deductions |

Run the complete test suite:

```bash
./mvnw clean verify
```

Docker must be running to execute the Testcontainers integration tests.

## Continuous Integration

A GitHub Actions workflow is configured to automatically build the application and execute the test suite on pushes and pull requests targeting the main branch.

## Known Limitations

V1 is scoped to transactional correctness. The following are known gaps:

- **No authentication or authorisation**: any client can create wallets and move funds between any wallets.
- **Wallet creation is a demo endpoint**: `POST /wallets` accepts an initial balance directly from the client, so balances can be seeded for testing. A production system would only change balances through deposits and transfers.
- **Single currency per transfer**: there is no currency conversion, and transfers between wallets with different currencies are not prevented.
- **Schema managed by Hibernate**: tables are created with `ddl-auto=update`; versioned migrations (e.g. Flyway) are not yet in place.
- **Plain-text error bodies**: error responses are simple messages rather than a structured format such as RFC 7807 Problem Details.
- **No query endpoints for payments**: payments can be created but not yet retrieved or listed via the API.

## Roadmap

### V1 — Transactional Payment Engine

- [x] Wallet and payment management
- [x] Transaction management
- [x] Pessimistic locking
- [x] Idempotent payment processing
- [x] Unit testing
- [x] PostgreSQL integration testing
- [x] Docker and Docker Compose configuration
- [x] GitHub Actions CI configuration

### V2 — Event-Driven Payment Architecture

- [ ] Kafka-based asynchronous messaging
- [ ] Transactional Outbox pattern
- [ ] Saga-based transaction coordination
- [ ] Redis-based rate limiting
- [ ] Service decomposition
- [ ] Enhanced observability and monitoring

## Project Status

V1 focuses on transactional correctness, concurrency safety, and reproducible backend development. Distributed payment architecture is planned for V2.