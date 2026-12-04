package com.afrikaf.crypto_payment_system.account;

import lombok.RequiredArgsConstructor;

import com.afrikaf.crypto_payment_system.account.dto.BalanceAccountResponse;
import com.afrikaf.crypto_payment_system.account.dto.CreateBalanceAccountRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@RestController
public class AccountController {

    private final AccountService accountService;


    @PostMapping("/api/v1/merchants/{merchantId}/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    public BalanceAccountResponse create(
            @PathVariable UUID merchantId,
            @Valid @RequestBody CreateBalanceAccountRequest request
    ) {
        return accountService.create(merchantId, request);
    }

    @GetMapping("/api/v1/merchants/{merchantId}/accounts")
    public List<BalanceAccountResponse> getForMerchant(@PathVariable UUID merchantId) {
        return accountService.getForMerchant(merchantId);
    }

    @GetMapping("/api/v1/accounts/{accountId}")
    public BalanceAccountResponse get(@PathVariable UUID accountId) {
        return accountService.get(accountId);
    }
}
