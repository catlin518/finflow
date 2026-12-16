# FinFlow — Transactional Payment Platform

FinFlow is a Java-based backend payment platform designed to explore reliable financial transactions, concurrency control, idempotent payment processing, and database consistency.

The project focuses on building a reliable payment engine using Spring Boot and PostgreSQL, supported by automated testing, containerisation, and continuous integration.

## Key Features

- **Wallet Management** — Manage digital wallets and account balances.
- **Payment Processing** — Execute wallet-to-wallet transfers with balance validation.
- **Transactional Consistency** — Use Spring-managed database transactions to ensure atomic debit and credit operations.
- **Concurrency Control** — Apply pessimistic database locking and consistent lock ordering to prevent concurrent overdrafts and reduce deadlock risk.
- **Idempotent Payments** — Prevent duplicate payment processing using idempotency keys and database-level unique constraints.
- **Exception Handling** — Centralised exception handling for payment and wallet operations.
- **Automated Testing** — Unit tests and integration tests backed by real PostgreSQL instances.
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

## Testing

### Unit Testing

Mockito-based tests validate payment service behaviour, including:

- Existing idempotency key handling
- Duplicate request validation
- Invalid idempotency keys
- Database constraint violation recovery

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