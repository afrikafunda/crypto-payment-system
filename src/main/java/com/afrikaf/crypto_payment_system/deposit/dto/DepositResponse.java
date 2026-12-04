
package com.afrikaf.crypto_payment_system.deposit.dto;

import com.afrikaf.crypto_payment_system.account.AssetNetwork;

import com.afrikaf.crypto_payment_system.account.AssetCode;
import com.afrikaf.crypto_payment_system.ledger.LedgerTransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record DepositResponse(
        UUID transactionId,
        UUID accountId,
        BigDecimal depositedAmount,
        AssetCode assetCode,
        AssetNetwork network,
        BigDecimal availableBalance,
        BigDecimal reservedBalance,
        LedgerTransactionStatus status,
        boolean replayed,
        LocalDateTime createdAt
) {
}
