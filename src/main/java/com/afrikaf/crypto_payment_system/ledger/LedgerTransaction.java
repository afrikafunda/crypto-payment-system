package com.afrikaf.crypto_payment_system.ledger;

import com.afrikaf.crypto_payment_system.account.AssetNetwork;

import com.afrikaf.crypto_payment_system.account.AssetCode;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "ledger_transactions")
public class LedgerTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 100)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private LedgerTransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LedgerTransactionStatus status;

    @Column(name = "balance_account_id", nullable = false)
    private UUID balanceAccountId;

    @Column(nullable = false, precision = 38, scale = 18)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_code", nullable = false, length = 12)
    private AssetCode assetCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_network", nullable = false, length = 20, updatable = false)
    private AssetNetwork network;


    @Column(name = "external_reference", length = 120)
    private String externalReference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "transaction", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Getter(AccessLevel.NONE)
    private List<LedgerEntry> entries = new ArrayList<>();

    public LedgerTransaction(
            String idempotencyKey,
            UUID balanceAccountId,
            BigDecimal amount,
            AssetCode assetCode,
            AssetNetwork network,
            String externalReference
    ) {
        this( idempotencyKey,balanceAccountId,  amount, assetCode, network, externalReference,
                LedgerTransactionType.DEPOSIT);
    }

    public LedgerTransaction(
            String idempotencyKey,
            UUID balanceAccountId,
            BigDecimal amount,
            AssetCode assetCode,
            AssetNetwork network,
            String externalReference,
            LedgerTransactionType type
    ) {
        this.idempotencyKey = idempotencyKey;
        this.type = type;
        this.status = LedgerTransactionStatus.POSTED;
        this.balanceAccountId = balanceAccountId;
        this.amount = amount;
        this.assetCode = assetCode;
        this.network = AssetNetwork.resolve(assetCode, network);
        this.externalReference = externalReference;
        this.createdAt = LocalDateTime.now();
    }

    public void addEntry(LedgerEntry entry) {
        if (entry.getAssetCode() != assetCode || entry.getNetwork() != network) {
            throw new IllegalArgumentException("Journal entry asset/network must match transaction.");
        }
        entry.attachTo(this);
        entries.add(entry);
    }

    public List<LedgerEntry> getEntries() {
        return List.copyOf(entries);
    }
}
