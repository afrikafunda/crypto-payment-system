package com.afrikaf.crypto_payment_system.ledger.dto;

import com.afrikaf.crypto_payment_system.account.AssetNetwork;

import com.afrikaf.crypto_payment_system.account.AssetCode;
import com.afrikaf.crypto_payment_system.ledger.EntrySide;
import com.afrikaf.crypto_payment_system.ledger.LedgerTransactionType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record LedgerEntryResponse(
        UUID id,
        UUID transactionId,
        LedgerTransactionType transactionType,
        String ledgerAccountCode,
        EntrySide side,
        BigDecimal amount,
        AssetCode assetCode,
        AssetNetwork network,
        LocalDateTime createdAt
) {
}
