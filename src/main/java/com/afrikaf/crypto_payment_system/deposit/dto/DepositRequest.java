package com.afrikaf.crypto_payment_system.deposit.dto;

import com.afrikaf.crypto_payment_system.account.AssetNetwork;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record DepositRequest(
        @NotNull(message = "amount is required")
        @Positive(message = "amount must be greater than zero")
        @Digits(integer = 20, fraction = 8, message = "amount supports up to 20 integer digits and 8 decimal places")
        BigDecimal amount,

        @NotBlank(message = "idempotencyKey is required")
        @Size(max = 100, message = "idempotencyKey must be at most 100 characters")
        String idempotencyKey,

        @Size(max = 120, message = "externalReference must be at most 120 characters")
        String externalReference,
        AssetNetwork network
) {
}
