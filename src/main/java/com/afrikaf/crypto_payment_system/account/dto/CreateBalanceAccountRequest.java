
package com.afrikaf.crypto_payment_system.account.dto;

import com.afrikaf.crypto_payment_system.account.AssetNetwork;

import com.afrikaf.crypto_payment_system.account.AssetCode;
import com.afrikaf.crypto_payment_system.account.AssetType;
import jakarta.validation.constraints.NotNull;

public record CreateBalanceAccountRequest(

        @NotNull(message = "assetCode is required")
        AssetCode assetCode,

        @NotNull(message = "assetType is required")
        AssetType assetType,
        AssetNetwork network

) {
}
