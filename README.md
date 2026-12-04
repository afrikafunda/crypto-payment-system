# Crypto Payment System

A Spring Boot REST API for managing merchant balances, converting currencies and processing withdrawals. Built for the Ezeebit take-home assignment using Java, MySQL and a modular monolith architecture.

## Prerequisites

- JDK 25
- MySQL running locally (default port: `3306`)
- Git
- Postman (optional, for API testing)

The project includes the Maven Wrapper, so a separate Maven installation is not required.

## Running locally

### 1. Clone the repository

Clone this repository and open a terminal in its root directory, where `pom.xml` is located.

Verify your Java version:

```bash
java -version
```

### 2. Create the database

Run the following in MySQL:

```sql
CREATE DATABASE IF NOT EXISTS crypto_payment_system;
```

Use a fresh database if you previously ran a version of the application without network support. Hibernate creates the tables automatically, but it does not reliably migrate existing uniqueness constraints.

### 3. Configure the database connection

The default configuration is in `src/main/resources/application.properties`. Set your local MySQL credentials using environment variables to avoid committing passwords.

In Bash or Git Bash:

```bash
export SPRING_DATASOURCE_URL='jdbc:mysql://localhost:3306/crypto_payment_system'
export SPRING_DATASOURCE_USERNAME='root'
export SPRING_DATASOURCE_PASSWORD='your_mysql_password'
```

Replace the placeholder password and username with your local credentials.

### 4. Start the application

```bash
bash ./mvnw spring-boot:run
```

On Windows PowerShell, after setting the equivalent environment variables with `$env:VARIABLE_NAME`, use `./mvnw.cmd spring-boot:run`.

The API runs at **http://localhost:8080** by default.

## API documentation and testing

Swagger UI: [http://localhost:8080/swagger-ui/index.html](http://localhost:8080/swagger-ui/index.html)

### Postman collection

The Postman collection is included in the repository root:

[`crypto-payments-system.postman_collection.json`](./crypto-payments-system.postman_collection.json)

1. Open Postman and select **Import**.
2. Select the JSON collection file from the repository root.
3. Ensure the requests point to `http://localhost:8080`.
4. Set any required collection or environment variables using the IDs returned by the API.
5. Run the requests in the following order.

| Step | Flow |
| --- | --- |
| Setup | Create a merchant and ZAR, USDT Tron and USDT Ethereum accounts. |
| Task 1 | Deposit funds, replay a deposit, verify balances and inspect ledger transactions. |
| Task 2 | Create a conversion quote, inspect reserved funds, execute the quote and verify balances. |
| Task 3 | Request a withdrawal, simulate success and failure callbacks, and verify the final balances. |

Use fresh idempotency keys for new transactions. To test retries, resend the original request with the same key and payload. For crypto operations, supply the appropriate blockchain network; fiat operations do not require one.

### Automated tests

The integration tests use a separate MySQL database. Ensure your MySQL user can create or access the test schema before running them.

```bash
export DB_USERNAME='root'
export DB_PASSWORD='your_mysql_password'
export DB_TEST_URL='jdbc:mysql://localhost:3306/crypto_payment_system_test?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC'
bash ./mvnw test
```

**Note:** The test configuration uses `create-drop`. Never point `DB_TEST_URL` at a database containing data you want to keep.

## Local development assumptions

- Exchange rates and payout providers are mocked; no real funds are transferred.
- The mock exchange rate defaults to R18.50 per USD-pegged unit, with a 0.5% spread and a 60-second quote validity period.
- Payout outcomes can be simulated through `POST /api/v1/payouts/callbacks`.
- Authentication and KYC are outside the assignment scope.

## Solution design

See [SOLUTION.md](./SOLUTION.md) for the architecture, diagrams, design decisions, transaction safety mechanisms, AI usage notes and proposed improvements.
