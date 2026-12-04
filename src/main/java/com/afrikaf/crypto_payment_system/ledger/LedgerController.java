package com.afrikaf.crypto_payment_system.ledger;

import lombok.RequiredArgsConstructor;

import com.afrikaf.crypto_payment_system.account.AccountService;
import com.afrikaf.crypto_payment_system.ledger.dto.LedgerEntryResponse;
import com.afrikaf.crypto_payment_system.ledger.dto.LedgerTransactionResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1")
public class LedgerController {

    private final LedgerService ledgerService;
    private final AccountService accountService;


    @GetMapping("/accounts/{accountId}/ledger-entries")
    public List<LedgerEntryResponse> getEntriesForAccount(@PathVariable UUID accountId) {
        accountService.findEntity(accountId); // 404 for an unknown account.
        return ledgerService.getEntriesForAccount(accountId);
    }

    @GetMapping("/ledger/transactions/{transactionId}")
    public LedgerTransactionResponse getTransaction(@PathVariable UUID transactionId) {
        return ledgerService.getTransaction(transactionId);
    }
}
