package com.afrikaf.crypto_payment_system.ledger.dto;

import com.afrikaf.crypto_payment_system.account.AssetNetwork;

import com.afrikaf.crypto_payment_system.account.AssetCode;
import com.afrikaf.crypto_payment_system.ledger.LedgerTransactionStatus;
import com.afrikaf.crypto_payment_system.ledger.LedgerTransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public record LedgerTransactionResponse(
        UUID id,
        LedgerTransactionType type,
        LedgerTransactionStatus status,
        UUID balanceAccountId,
        BigDecimal amount,
        AssetCode assetCode,
        AssetNetwork network,
        String externalReference,
        LocalDateTime createdAt,
        List<LedgerEntryResponse> entries
) {
}
