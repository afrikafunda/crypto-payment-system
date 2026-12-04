package com.afrikaf.crypto_payment_system.merchant.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record MerchantResponse(
        UUID id,
        String name,
        LocalDateTime createdAt
) {
}
