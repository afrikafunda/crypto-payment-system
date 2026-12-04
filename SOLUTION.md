# Crypto Payment System — Solution

## 1. Scope and approach

I chose Tasks 1–3: holding merchant balances, converting currencies, and withdrawing funds. These form the core money movement lifecycle and share the same accounting and transaction-safety requirements. My priority was to make these flows understandable, consistent and safe under retries, rather than implement all six tasks superficially.

The application is a Java/Spring Boot REST API backed by MySQL. Exchange rates and payout partners are represented by mock adapters; no real money moves. Tasks 4–6 are described as extensions below, not as completed functionality.

## 2. Overall architecture

I chose a **modular monolith**, organised by business capability rather than global controller/service/repository folders. For the current volume and assignment scope, one application and one relational database make deployment simpler and allow related money movements to commit atomically. Microservices would introduce distributed transaction and operational complexity without a demonstrated need at this stage.

```mermaid
flowchart LR
    Client[Merchant dashboard / Postman] --> API[REST controllers]
    subgraph App[Spring Boot modular monolith]
        API --> M[Merchant]
        API --> A[Account]
        API --> D[Deposit]
        API --> C[Conversion]
        API --> W[Withdrawal]
        M --> A
        D --> A
        C --> A
        W --> A
        D --> L[Ledger]
        C --> L
        W --> L
        C --> E[ExchangeRateProvider]
        W --> P[PayoutRail]
    end
    M --> DB[(MySQL)]
    A --> DB
    L --> DB
    C --> DB
    W --> DB
    E --> FX[Mock exchange-rate service]
    P --> Rail[Mock payout partner]
    Rail -. Simulated callback .-> API
```

| Module | Responsibility |
| --- | --- |
| `merchant` | Create and identify merchants. |
| `account` | Manage currency/network-specific accounts and available/reserved funds. |
| `deposit` | Validate and credit incoming funds, with idempotent processing. |
| `ledger` | Post balanced journals and expose the audit trail. |
| `conversion` | Quote, reserve, execute, cancel and expire conversions. |
| `withdrawal` | Reserve funds, submit payouts and process their outcomes. |
| `common` | Consistent API errors and exception handling. |

Controllers handle HTTP requests, services coordinate business rules, repositories handle persistence, and DTOs/mappers separate API contracts from entities. Conversion and withdrawal each separate external-call orchestration from transactional lifecycle operations.

### Shared data model

```mermaid
erDiagram
    MERCHANT ||--o{ BALANCE_ACCOUNT : owns
    BALANCE_ACCOUNT ||--o{ CONVERSION_QUOTE : source
    BALANCE_ACCOUNT ||--o{ CONVERSION_QUOTE : target
    BALANCE_ACCOUNT ||--o{ WITHDRAWAL : funds
    LEDGER_TRANSACTION ||--|{ LEDGER_ENTRY : contains
    BALANCE_ACCOUNT o|--o{ LEDGER_ENTRY : attributed_to
    BALANCE_ACCOUNT {
        uuid id PK
        uuid merchant_id FK
        string asset_code
        string asset_network
        string asset_type
        decimal available_balance
        decimal reserved_balance
    }
    LEDGER_TRANSACTION {
        uuid id PK
        string idempotency_key UK
        string type
        string asset_code
        string asset_network
        string external_reference
    }
    LEDGER_ENTRY {
        uuid id PK
        string ledger_account_code
        string side
        decimal amount
        string asset_code
        string asset_network
    }
```

A balance account is unique per merchant, asset and network. For example, USDT on Tron and USDT on Ethereum are separate accounts. Fiat uses `NONE` as its network. Supported combinations are explicitly validated; this is a limited registry rather than an exhaustive list of currencies and chains.

Money is represented using `BigDecimal` and fixed-precision database columns (`DECIMAL(38,18)` for monetary amounts). The current business rules accept up to two decimal places for fiat and eight for non-fiat amounts. Excess input precision is rejected rather than silently rounded; conversion output is rounded down to the target precision. Production precision and limits should be configured per asset, including on-chain token decimals.

---

## 3. Task 1 — Hold merchant money across currencies

### Design

Each merchant can own multiple balance accounts. I maintain an available balance and a reserved balance on each account, with total balance derived from their sum. The account is a fast balance projection, while the double-entry ledger explains posted changes to the merchant's total funds.

The deposit service validates the amount, account and network, checks the idempotency key, locks the account row and checks the key again before posting the deposit. The ledger entries and balance update are committed in the same database transaction.

```mermaid
flowchart TD
    A[Deposit request] --> B[DepositController / validation]
    B --> C[DepositService: check idempotency]
    C --> D{Existing key?}
    D -- Yes --> E[Return existing result or conflict]
    D -- No --> F[Lock balance account and recheck key]
    F --> G{Valid amount and network?}
    G -- No --> H[Reject request]
    G -- Yes --> I[LedgerService.recordDeposit]
    I --> J[Debit system deposit clearing]
    I --> K[Credit merchant ledger account]
    I --> L[Increase available balance]
    J --> M[(Atomic MySQL commit)]
    K --> M
    L --> M
```

For a R25,000 deposit, the journal records:

| Ledger account | Debit (ZAR) | Credit (ZAR) |
| --- | ---: | ---: |
| System deposit clearing | 25,000 | — |
| Merchant account | — | 25,000 |

Every journal must balance within one asset/network. System clearing accounts are identified by ledger account codes, not merchant balance-account UUIDs. Their entries are accessible through the full ledger transaction. These clearing accounts are internal accounting counterparts, not evidence that external cash or crypto has been reconciled.

### API surface

| Method | Endpoint | Purpose |
| --- | --- | --- |
| POST | `/api/v1/merchants` | Create merchant. |
| GET | `/api/v1/merchants/{merchantId}` | Read merchant. |
| POST | `/api/v1/merchants/{merchantId}/accounts` | Create an asset/network account. |
| GET | `/api/v1/merchants/{merchantId}/accounts` | List merchant balances. |
| GET | `/api/v1/accounts/{accountId}` | Read an individual balance. |
| POST | `/api/v1/accounts/{accountId}/deposits` | Credit funds. |
| GET | `/api/v1/accounts/{accountId}/ledger-entries` | View merchant ledger entries. |
| GET | `/api/v1/ledger/transactions/{transactionId}` | Inspect a complete journal. |

**Trade-off:** The deposit API assumes funds have already been confirmed by trusted surrounding infrastructure. It does not verify blockchain transactions itself. Request idempotency protects identical retries, but the same external payment submitted under a different key is not independently deduplicated yet. The ledger explains posted totals; reservations are tracked through account state and quote/withdrawal records, not separate reservation journals.

---

## 4. Task 2 — Convert one currency into another

### Design

I separated conversion into **quote and execute**. A quote uses a fresh reference rate, applies a configurable spread (default 0.5%), calculates the target amount and reserves the source funds. The quote is valid for 60 seconds by default.

On execution, the service refreshes the market rate. If the latest target-per-source rate is below the offered rate, the quote becomes `RATE_MOVED` and the reservation is released. Otherwise the original offered rate is honoured. Expired or cancelled quotes also release funds. A scheduled expiry job handles abandoned quotes.

```mermaid
sequenceDiagram
    participant M as Merchant
    participant C as ConversionService
    participant R as ExchangeRateProvider
    participant L as ConversionQuoteLifecycleService
    participant DB as Accounts / MySQL
    participant J as LedgerService
    M->>C: Request quote
    C->>R: Fetch rate outside transaction
    R-->>C: Reference rate and timestamp
    C->>L: Create quote with offered rate
    L->>DB: Lock source, check funds, reserve and persist
    L-->>M: QUOTED with amount and expiry
    M->>C: Execute quote
    C->>R: Refresh market rate outside transaction
    R-->>C: Latest rate
    C->>L: Execute stored quote
    L->>DB: Lock quote and required accounts
    alt Expired or unfavourable rate
        L->>DB: Release funds and update status
    else Valid quote and acceptable rate
        L->>J: Post source and target journals
        J->>DB: Consume reservation and credit target
        L->>DB: Mark EXECUTED in same transaction
    end
    L-->>M: Final quote status
```

Retries of an already completed quote return its stored state without moving money again. The diagram shows the first successful request path; terminal-state retries and invalid provider responses bypass the normal execution path.

For example, converting R5,000 at a mock reference price of R18.50 per USDT with a 0.5% spread produces approximately 268.91891891 USDT. The source journal is balanced in ZAR and the target journal in USDT on the chosen network. Both journals, both balance changes and the quote status are committed atomically.

### API surface

| Method | Endpoint | Purpose |
| --- | --- | --- |
| POST | `/api/v1/merchants/{merchantId}/conversion-quotes` | Create quote and reserve source funds. |
| GET | `/api/v1/conversion-quotes/{quoteId}` | Inspect quote and status. |
| POST | `/api/v1/conversion-quotes/{quoteId}/execute` | Recheck and execute the quote. |
| POST | `/api/v1/conversion-quotes/{quoteId}/cancel` | Cancel an open quote and release funds. |

### Key decisions and trade-offs

- **Reservation at quote time:** Prevents the same funds being committed to another conversion or withdrawal. The trade-off is temporarily unavailable funds, mitigated by expiry and cancellation.
- **External calls outside transactions:** Slow rate requests do not hold database locks. Rates are checked for the correct pair, positive value and freshness; invalid responses prevent execution. A dependency failure during execution leaves an open quote reserved until a retry, cancellation or expiry.
- **Concurrency:** The source is locked before reservation. Execution locks the quote and both balance accounts; account locks are requested in UUID order to reduce opposite-direction deadlocks.
- **Market risk:** Spread and rechecking reduce exposure but do not guarantee a real market fill. The mock rate provider is deterministic and prices currency pairs, not network-specific liquidity. Direct same-currency cross-chain transfers are deliberately unsupported.

---

## 5. Task 3 — Withdrawals and payouts

### Design

Payouts are asynchronous because an external provider accepting a request does not mean the money has reached its destination. I reserve funds and persist the withdrawal before submitting it through the `PayoutRail` interface. The submission happens outside the database transaction, using the withdrawal UUID as a stable client reference.

```mermaid
sequenceDiagram
    participant M as Merchant
    participant W as WithdrawalService
    participant L as WithdrawalLifecycleService
    participant DB as Accounts / MySQL
    participant P as PayoutRail
    participant J as LedgerService
    M->>W: Request withdrawal with idempotency key
    W->>L: Reserve withdrawal
    L->>DB: Lock account, reserve funds, persist PENDING
    L-->>W: Committed withdrawal UUID
    W->>P: Submit payout with stable reference
    P-->>W: Provider reference
    W->>L: Mark PROCESSING
    W-->>M: Accepted withdrawal
    P->>W: Success or failure callback
    W->>L: Process callback
    L->>DB: Lock withdrawal and account
    alt Success
        L->>J: Post withdrawal journal and consume reserve
        L->>DB: Mark SUCCEEDED
    else Confirmed failure
        L->>DB: Release reserve and mark FAILED
    end
    L-->>P: Final status via callback response
```

The withdrawal lifecycle is `PENDING → PROCESSING → SUCCEEDED / FAILED`. Repeated terminal callbacks with the same outcome do not move money again. Conflicting final outcomes or mismatched known provider references are rejected.

An ambiguous submission failure is not treated as a confirmed payout failure. Funds stay reserved, because the provider may already have accepted the request. A retry of a pending withdrawal can resubmit with the same reference. This relies on provider-side idempotency; the current mock only deduplicates in memory, not durably across restarts.

### API surface

| Method | Endpoint | Purpose |
| --- | --- | --- |
| POST | `/api/v1/accounts/{accountId}/withdrawals` | Reserve and submit payout. |
| GET | `/api/v1/withdrawals/{withdrawalId}` | Check withdrawal status. |
| POST | `/api/v1/payouts/callbacks` | Receive provider outcome. |

**Trade-off:** The current payout interface carries the asset, network, amount and destination, but does not implement real destination validation or provider routing. A durable submission queue and provider status reconciliation would be needed to recover automatically from crashes or lost callbacks.

---

## 6. How Tasks 1–3 fit together

All three flows use the same account model and ledger. Deposits increase the total balance, conversions move value between accounts, and withdrawals decrease the total only after confirmed success. Conversion and withdrawal compete for the same available balance, so both use the account's locking and reservation rules rather than maintaining separate pools of funds.

```mermaid
flowchart LR
    D[Confirmed deposit] --> Z[ZAR account]
    Z --> Q[Conversion quote]
    Q --> R[Reserve ZAR]
    R --> X[Execute conversion]
    X --> U[USDT Tron account]
    U --> W[Reserve withdrawal]
    W --> P[External payout]
    P -- Confirmed failure --> U
    P -- Success --> S[Consume reservation]
    D -. Deposit journal .-> L[(Shared ledger)]
    X -. Two currency journals .-> L
    S -. Withdrawal journal .-> L
```

The following example uses one fictional South African merchant and rounded display values for the conversion:

| Event | ZAR available | ZAR reserved | USDT Tron available | USDT Tron reserved |
| --- | ---: | ---: | ---: | ---: |
| Deposit R25,000 | 25,000 | 0 | 0 | 0 |
| Quote R5,000 conversion | 20,000 | 5,000 | 0 | 0 |
| Execute quote | 20,000 | 0 | 268.92 | 0 |
| Request 100 USDT withdrawal | 20,000 | 0 | 168.92 | 100 |
| Payout succeeds | 20,000 | 0 | 168.92 | 0 |

If the payout fails instead, the final USDT available balance returns to approximately 268.92. An Ethereum USDT account would remain unaffected throughout.

## 7. Safety, failure handling and testing

| Scenario | Current design / expected behaviour |
| --- | --- |
| Duplicate deposit or withdrawal request | Reuse the original operation when the key and request match; conflicting payloads are rejected. |
| Duplicate conversion execution | Return stored quote state; no second conversion. |
| Duplicate payout callback | Terminal-state check prevents a second journal or release. |
| Concurrent spending | Pessimistic row locks and available-balance checks protect reservations. Unique database constraints provide an additional safeguard. |
| Negative amount or excessive precision | Reject invalid input rather than silently adjusting it. |
| Incorrect blockchain network | Reject request before posting or reserving funds. |
| Stale or invalid exchange rate | Reject the rate; do not execute a conversion using it. |
| Unfavourable rate movement / expiry | Release the quote reservation and persist its final status. |
| Payout timeout / unknown result | Keep funds reserved; retry using a stable reference or investigate provider status. Automated recovery is not yet implemented. |
| Confirmed payout failure | Restore available funds without posting a successful withdrawal journal. |

The project includes integration tests for deposit idempotency, quote reservation/execution/cancellation, insufficient funds, withdrawal outcomes and simultaneous withdrawals. Postman is also useful for demonstrating the three workflows, inspecting balances and tracing ledger entries. I would not treat sequential Postman requests as proof of concurrency safety, and the deterministic mock does not demonstrate actual market volatility. Test execution results are not asserted here.

---

## 8. How the remaining tasks would fit into the design

### Task 4 — Accept an incoming crypto payment

I would add a `payment` module receiving notifications from the existing blockchain confirmation service. A payment record would track the network, token identity, transaction hash, event/output index, destination account and confirmation status. The unique payment identity must distinguish multiple transfers within the same blockchain transaction.

Notifications would update the existing payment record without moving its state backwards. Once the configured finality threshold is reached, the payment service would post a deposit using a stable payment-derived key and atomically mark the payment as credited. Before that point, the payment is visible but not spendable. Chain re-organisations would require reconciliation and a controlled reversal process rather than deleting posted ledger entries.

### Task 5 — Auto-settle incoming crypto to local currency

I would add a merchant settlement policy and an asynchronous settlement workflow. Once a deposit is confirmed, a settlement job would calculate the configured percentage and invoke the existing conversion flow using a deterministic key tied to the payment and policy snapshot.

The merchant would see the received amount, the amount awaiting conversion and the final local-currency amount. If conversion fails or rates are unavailable, the workflow can retry under explicit pricing and expiry rules, or mark the settlement for attention. To guarantee that the configured share remains available for settlement, it should be earmarked atomically when the deposit is credited; this would require an extension to the current reservation model.

### Task 6 — Route payouts across countries and partners

I would extend the existing `PayoutRail` boundary with a routing service and partner adapters. Routing would consider the merchant's settlement country, currency, network, destination type, partner limits and availability. The chosen route and provider attempt would be persisted against the withdrawal.

A confirmed rejection before funds move may allow another partner to be selected. A timeout or unknown result must first be reconciled with the original partner; failing over blindly risks paying the merchant twice. All attempts share one logical withdrawal and one reservation, with only a confirmed success consuming funds.

```mermaid
flowchart LR
    B[Blockchain confirmation service] --> P[Task 4: Payment intake]
    P --> D[Task 1: Deposit / ledger]
    D --> A[Merchant accounts]
    D --> S[Task 5: Settlement policy and job]
    S --> C[Task 2: Conversion]
    C --> A
    A --> W[Task 3: Withdrawal]
    W --> R[Task 6: Payout router]
    R --> X[Partner A]
    R --> Y[Partner B]
```

---

## 9. Assumptions and deliberate scope boundaries

- The merchant is already identified by a trusted request context, as permitted by the brief. Authentication, authorisation, KYC and callback signature verification are not implemented as production security controls.
- Incoming deposit requests represent confirmed funds; Task 4 would supply the real confirmation-to-credit workflow.
- The selected network is explicitly provided for crypto operations and must match the relevant account. Fiat has no blockchain network. Actual token contracts, wallet address checks and chain finality are delegated to surrounding services or future adapters.
- Exchange rates and payout submission are mocked. The conversion currently models internal accounting, not a guaranteed executable trade with a liquidity provider.
- The supported currency/network list is intentionally limited. Additional local currencies such as NGN and KES and country-specific settlement rules would require configuration and adapter support.
- Idempotency keys are currently unique within their relevant persistence scopes; production keys should be scoped to merchant and operation, with durable external-event identifiers.
- The schema uses Hibernate for local development. The network-aware schema change requires a clean development database or an explicit migration; historical crypto balances must never be assigned arbitrary networks.

## 10. AI usage notes

I used AI as a development and learning aid throughout the assignment, rather than treating its first output as the final design.

| Area | How I used AI |
| --- | --- |
| Boilerplate | Generated initial REST API, entity, DTO and repository scaffolding after deciding on the rough structure. |
| Debugging | Investigated implementation issues, reviewed errors and explored potential fixes. |
| Domain learning | Built familiarity with stablecoins, blockchain networks, double-entry accounting, payout rails, idempotency and payment-handling practices. |
| Research | Explored related open-source repositories and approaches to payment system design. |
| Testing | Generated realistic South African dummy data, Postman scenarios and suggested edge cases. |
| Design review | Weighed trade-offs, potential design flaws and the gap between the assignment and production requirements. |

**Accepted:** I used AI-generated scaffolding and suggestions such as separating quote/execution, reserving funds, balanced journals and idempotent processing where they aligned with the requirements.

**Changed:** I revisited the initial currency-only model after identifying that USDT on different networks was treated as one asset identity. I directed the network-aware change across accounts, deposits, conversions, the ledger and payouts. I also requested transaction IDs and types in ledger-entry responses to make the audit trail easier to inspect, and separated response mapping from business services.

**Rejected / deferred:** I chose not to expand the assignment into a distributed microservices platform, build real provider integrations or implement cross-chain transfers simply because those were possible extensions. The scope was kept around three connected money flows. I also avoided presenting mocked integrations, spread-based pricing or manual retry handling as complete production guarantees.

AI assisted with drafting this document and the diagrams as well. My responsibility is to review the implementation, understand the decisions and verify the behaviour before submission.

## 11. What I would improve with more time

My next focus would be strengthening financial correctness and operational recovery rather than introducing more architecture for its own sake.

1. **Durable payout recovery:** Introduce a transactional outbox and background worker so the reservation and payout submission intent commit together. Use stable provider idempotency keys, bounded retries, backoff and provider status reconciliation. Add explicit handling for ambiguous outcomes.
2. **External payment deduplication:** Enforce uniqueness for trusted external payment identities independently of client idempotency keys. This prevents duplicate credit even when a sender changes the request key.
3. **Hedging and executable rates:** Consider hedging alongside the spread to actively reduce exposure to market fluctuations, protect margins and make conversion outcomes more predictable. Integrate executable quotes or actual liquidity execution rather than relying solely on a spot-rate check.
4. **Reconciliation and ledger completeness:** Reconcile internal journals with bank, blockchain and liquidity-provider statements. Add explicit reservation/release history, controlled adjustment journals and tools to rebuild or verify balance projections against the ledger.
5. **Concurrency and failure testing:** Expand real MySQL integration tests for competing conversions and withdrawals, duplicate callbacks, transaction rollback, deadlocks, provider timeouts, application restarts and changing exchange rates. Use load tests to measure behaviour during payday or retail-event bursts. Add bounded deadlock retries and review transaction isolation for concurrent idempotency lookups.
6. **Observability:** Add structured logs, metrics and alerts so failed transactions, stuck payouts and external provider issues can be identified quickly. Correlate requests using operation and provider references without logging sensitive information.
7. **Production hardening:** Introduce versioned database migrations, per-asset precision and limits, merchant-scoped access controls, authenticated callbacks and externalised secrets. Add indexes and pagination for large ledger histories.

I would retain the modular monolith until there is a genuine need to deploy or scale a particular capability independently. The module boundaries already provide a starting point for that evolution, but preserving financial consistency would remain the priority.
