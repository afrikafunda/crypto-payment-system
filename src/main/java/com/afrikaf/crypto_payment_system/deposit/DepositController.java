package com.afrikaf.crypto_payment_system.deposit;

import lombok.RequiredArgsConstructor;

import com.afrikaf.crypto_payment_system.deposit.dto.DepositRequest;
import com.afrikaf.crypto_payment_system.deposit.dto.DepositResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/accounts/{accountId}/deposits")
public class DepositController {

    private final DepositService depositService;


    @PostMapping
    public ResponseEntity<DepositResponse> deposit(
            @PathVariable UUID accountId,
            @Valid @RequestBody DepositRequest request
    ) {
        DepositResponse response = depositService.deposit(accountId, request);
        return response.replayed()
                ? ResponseEntity.ok(response)
                : ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
