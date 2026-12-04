
package com.afrikaf.crypto_payment_system.ledger;

import com.afrikaf.crypto_payment_system.account.AssetNetwork;

import com.afrikaf.crypto_payment_system.account.AssetCode;
import com.afrikaf.crypto_payment_system.account.BalanceAccount;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "ledger_entries")
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "transaction_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_ledger_entry_transaction")
    )
    private LedgerTransaction transaction;

    // Null for system-side ledger accounts; populated for the merchant's balance account.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "balance_account_id",
            foreignKey = @ForeignKey(name = "fk_ledger_entry_balance_account")
    )
    private BalanceAccount balanceAccount;

    @Column(name = "ledger_account_code", nullable = false, length = 100)
    private String ledgerAccountCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_side", nullable = false, length = 10)
    private EntrySide side;

    @Column(nullable = false, precision = 38, scale = 18)
    private BigDecimal amount;

    // Snapshot the asset code on the journal row for audit/history purposes.
    @Enumerated(EnumType.STRING)
    @Column(name = "asset_code", nullable = false, length = 12)
    private AssetCode assetCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_network", nullable = false, length = 20, updatable = false)
    private AssetNetwork network;


    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public LedgerEntry(
            BalanceAccount balanceAccount,
            String ledgerAccountCode,
            EntrySide side,
            BigDecimal amount,
            AssetCode assetCode,
            AssetNetwork network
    ) {
        if (balanceAccount != null && (balanceAccount.getAssetCode() != assetCode
                || balanceAccount.getNetwork() != network)) {
            throw new IllegalArgumentException("Journal entry does not match balance account asset/network.");
        }
        this.balanceAccount = balanceAccount;
        this.ledgerAccountCode = ledgerAccountCode;
        this.side = side;
        this.amount = amount;
        this.assetCode = assetCode;
        this.network = AssetNetwork.resolve(assetCode, network);
        this.createdAt = LocalDateTime.now();
    }

    void attachTo(LedgerTransaction transaction) {
        this.transaction = transaction;
    }
}
