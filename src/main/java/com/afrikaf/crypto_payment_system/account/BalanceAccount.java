package com.afrikaf.crypto_payment_system.account;

import com.afrikaf.crypto_payment_system.merchant.Merchant;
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
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(
        name = "balance_accounts",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_balance_account_merchant_asset_network",
                columnNames = {"merchant_id", "asset_code", "asset_network"}
        )
)
public class BalanceAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "merchant_id",
            nullable = false,
            foreignKey = @ForeignKey(name = "fk_balance_account_merchant")
    )
    private Merchant merchant;

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_code", nullable = false, length = 12)
    private AssetCode assetCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "asset_network", nullable = false, length = 20, updatable = false)
    private AssetNetwork network;


    @Enumerated(EnumType.STRING)
    @Column(name = "asset_type", nullable = false, length = 20)
    private AssetType assetType;

    // Cached balance projection. The ledger remains the audit trail.
    @Column(name = "available_balance", nullable = false, precision = 38, scale = 18)
    private BigDecimal availableBalance = BigDecimal.ZERO;

    // Reserved funds cannot be spent or reserved a second time.
    @Column(name = "reserved_balance", nullable = false, precision = 38, scale = 18)
    private BigDecimal reservedBalance = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public BalanceAccount(Merchant merchant, AssetCode assetCode, AssetType assetType, AssetNetwork network) {
        this.merchant = merchant;
        this.assetCode = assetCode;
        this.network = AssetNetwork.resolve(assetCode, network);
        if (assetType != AssetNetwork.typeOf(assetCode)) {
            throw new IllegalArgumentException("Asset type does not match asset code.");
        }
        this.assetType = assetType;
        this.availableBalance = BigDecimal.ZERO;
        this.reservedBalance = BigDecimal.ZERO;
        this.createdAt = LocalDateTime.now();
    }

    public void creditAvailable(BigDecimal amount) {
        requirePositive(amount);
        this.availableBalance = this.availableBalance.add(amount);
    }

    public void reserveAvailable(BigDecimal amount) {
        requirePositive(amount);
        if (availableBalance.compareTo(amount) < 0) {
            throw new IllegalStateException("Available balance is insufficient to reserve this amount.");
        }
        this.availableBalance = this.availableBalance.subtract(amount);
        this.reservedBalance = this.reservedBalance.add(amount);
    }

    public void releaseReserved(BigDecimal amount) {
        requirePositive(amount);
        if (reservedBalance.compareTo(amount) < 0) {
            throw new IllegalStateException("Reserved balance is insufficient to release this amount.");
        }
        this.reservedBalance = this.reservedBalance.subtract(amount);
        this.availableBalance = this.availableBalance.add(amount);
    }

    public void consumeReserved(BigDecimal amount) {
        requirePositive(amount);
        if (reservedBalance.compareTo(amount) < 0) {
            throw new IllegalStateException("Reserved balance is insufficient to complete this operation.");
        }
        this.reservedBalance = this.reservedBalance.subtract(amount);
    }

    public BigDecimal getTotalBalance() {
        return availableBalance.add(reservedBalance);
    }

    public String getMerchantLedgerAccountCode() {
        return "MERCHANT:" + id + ":AVAILABLE";
    }

    private void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero.");
        }
    }
}
