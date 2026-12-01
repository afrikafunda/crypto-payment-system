
package com.afrikaf.crypto_payment_system.ledger.dto;

import com.afrikaf.crypto_payment_system.account.AssetCode;
import com.afrikaf.crypto_payment_system.ledger.EntrySide;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record LedgerEntryResponse(
        UUID id,
        String ledgerAccountCode,
        EntrySide side,
        BigDecimal amount,
        AssetCode assetCode,
        LocalDateTime createdAt
) {
}
