
package com.afrikaf.crypto_payment_system.account.dto;

import com.afrikaf.crypto_payment_system.account.AssetNetwork;

import com.afrikaf.crypto_payment_system.account.AssetCode;
import com.afrikaf.crypto_payment_system.account.AssetType;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record BalanceAccountResponse(
        UUID id,
        UUID merchantId,
        AssetCode assetCode,
        AssetType assetType,
        AssetNetwork network,
        BigDecimal availableBalance,
        BigDecimal reservedBalance,
        BigDecimal totalBalance,
        LocalDateTime createdAt
) {
}
