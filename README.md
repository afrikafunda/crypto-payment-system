# Crypto Payment System

A Spring Boot REST API for managing merchant balances, converting currencies and processing withdrawals. Built using Java, MySQL and a modular monolith architecture.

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

### 3. Create the application configuration

`application.properties` is intentionally not committed because it contains local database configuration. After cloning, create the file `src/main/resources/application.properties` with the following contents:

```properties
spring.application.name=crypto-payment-system

spring.datasource.url=jdbc:mysql://localhost:3306/crypto_payment_system
spring.datasource.username=${DB_USERNAME:root}
spring.datasource.password=${DB_PASSWORD}

spring.jpa.hibernate.ddl-auto=update
spring.jpa.open-in-view=false
spring.jpa.show-sql=true
spring.jpa.properties.hibernate.format_sql=true

server.error.include-message=always

# Conversion quote behaviour (local mock provider)
conversion.spread=0.005
conversion.quote-ttl-seconds=60
conversion.max-rate-age-seconds=15
conversion.expiry-check-ms=15000
conversion.mock.zar-per-usd=18.50000000
```

Set your local MySQL credentials before starting the application. In Bash or Git Bash:

```bash
export DB_USERNAME='root'
export DB_PASSWORD='your_mysql_password'
```

In Windows PowerShell:

```powershell
$env:DB_USERNAME = 'root'
$env:DB_PASSWORD = 'your_mysql_password'
```

Replace the placeholders with your local credentials. Keep the configuration file and real credentials out of version control.

The conversion settings configure a 0.5% spread, 60-second quote validity, maximum rate age of 15 seconds, a 15-second delay between expiry checks and a simulated rate of R18.50 per USD-pegged unit. These settings can be changed locally without modifying Java code. The SQL logging and schema update settings are intended for development only.

### 4. Start the application

```bash
bash ./mvnw spring-boot:run
```

On Windows PowerShell, after setting the environment variables above, use `./mvnw.cmd spring-boot:run`.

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

## Local development assumptions

- Exchange rates and payout providers are mocked; no real funds are transferred.
- The mock exchange rate defaults to R18.50 per USD-pegged unit, with a 0.5% spread and a 60-second quote validity period.
- Payout outcomes can be simulated through `POST /api/v1/payouts/callbacks`.
- Authentication and KYC are outside the assignment scope.

## Solution design

See [SOLUTION.md](./SOLUTION.md) for the architecture, diagrams, design decisions, transaction safety mechanisms, AI usage notes and proposed improvements.
