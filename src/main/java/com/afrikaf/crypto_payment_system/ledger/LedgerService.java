
package com.afrikaf.crypto_payment_system.ledger;

import lombok.RequiredArgsConstructor;

import com.afrikaf.crypto_payment_system.account.BalanceAccount;
import com.afrikaf.crypto_payment_system.common.exception.ResourceNotFoundException;
import com.afrikaf.crypto_payment_system.ledger.dto.LedgerEntryResponse;
import com.afrikaf.crypto_payment_system.ledger.dto.LedgerTransactionResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Service
public class LedgerService {

    private final LedgerTransactionRepository transactionRepository;
    private final LedgerEntryRepository entryRepository;

    /**
     * Posts a balanced two-entry journal and updates the merchant balance projection.
     * The caller must run inside a database transaction and lock the balance account.
     */
    @Transactional
    public LedgerTransaction recordDeposit(
            BalanceAccount account,
            BigDecimal amount,
            String idempotencyKey,
            String externalReference
    ) {
        account.creditAvailable(amount);

        LedgerTransaction transaction = new LedgerTransaction(
                idempotencyKey,
                account.getId(),
                amount,
                account.getAssetCode(),
                externalReference
        );

        String clearingCode = "SYSTEM:DEPOSIT_CLEARING:" + account.getAssetCode();
        String merchantCode = account.getMerchantLedgerAccountCode();

        // A deposit debits the system clearing account and credits the merchant liability.
        transaction.addEntry(new LedgerEntry(
                null, clearingCode, EntrySide.DEBIT, amount,
                account.getAssetCode()
        ));

        transaction.addEntry(new LedgerEntry(
                account, merchantCode, EntrySide.CREDIT, amount,
                account.getAssetCode()
        ));

        assertBalancedForOneAsset(transaction.getEntries());
        return transactionRepository.save(transaction);
    }

    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> getEntriesForAccount(UUID accountId) {
        return entryRepository.findByBalanceAccount_IdOrderByCreatedAtDesc(accountId)
                .stream()
                .map(this::toEntryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public LedgerTransactionResponse getTransaction(UUID transactionId) {
        LedgerTransaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Ledger transaction " + transactionId + " was not found."
                ));
        return toTransactionResponse(transaction);
    }

    @Transactional(readOnly = true)
    public LedgerTransaction findByIdempotencyKey(String idempotencyKey) {
        return transactionRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
    }

    private void assertBalancedForOneAsset(List<LedgerEntry> entries) {
        BigDecimal debits = entries.stream()
                .filter(entry -> entry.getSide() == EntrySide.DEBIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal credits = entries.stream()
                .filter(entry -> entry.getSide() == EntrySide.CREDIT)
                .map(LedgerEntry::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        boolean oneAsset = entries.stream()
                .map(LedgerEntry::getAssetCode)
                .distinct()
                .count() == 1;

        if (!oneAsset || debits.compareTo(credits) != 0) {
            throw new IllegalStateException(
                    "Ledger transaction is not balanced for a single asset."
            );
        }
    }

    public LedgerTransactionResponse toTransactionResponse(LedgerTransaction transaction) {
        return new LedgerTransactionResponse(
                transaction.getId(),
                transaction.getType(),
                transaction.getStatus(),
                transaction.getBalanceAccountId(),
                transaction.getAmount(),
                transaction.getAssetCode(),
                transaction.getExternalReference(),
                transaction.getCreatedAt(),
                transaction.getEntries().stream()
                        .map(this::toEntryResponse)
                        .toList()
        );
    }

    private LedgerEntryResponse toEntryResponse(LedgerEntry entry) {
        return new LedgerEntryResponse(
                entry.getId(),
                entry.getLedgerAccountCode(),
                entry.getSide(),
                entry.getAmount(),
                entry.getAssetCode(),
                entry.getCreatedAt()
        );
    }
}
