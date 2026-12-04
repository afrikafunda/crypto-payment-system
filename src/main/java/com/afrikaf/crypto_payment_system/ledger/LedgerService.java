package com.afrikaf.crypto_payment_system.ledger;

import com.afrikaf.crypto_payment_system.ledger.mapper.LedgerMapper;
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
    private final LedgerMapper ledgerMapper;

    /**
     * Posts a balanced two-entry deposit journal and updates the merchant balance projection.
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
                account.getNetwork(),
                externalReference
        );

        String clearingCode = "SYSTEM:DEPOSIT_CLEARING:" + account.getAssetCode() + networkSuffix(account);
        String merchantCode = account.getMerchantLedgerAccountCode();

        transaction.addEntry(new LedgerEntry(
                null, clearingCode, EntrySide.DEBIT, amount, account.getAssetCode(), account.getNetwork()
        ));
        transaction.addEntry(new LedgerEntry(
                account, merchantCode, EntrySide.CREDIT, amount, account.getAssetCode(), account.getNetwork()
        ));

        assertBalancedForOneAsset(transaction.getEntries());
        return transactionRepository.save(transaction);
    }

    /**
     * Posts two independently balanced, single-asset journals for one conversion.
     * Both journals and both balance projection changes participate in the caller's transaction.
     */
    @Transactional
    public List<LedgerTransaction> recordConversion(
            UUID conversionId,
            BalanceAccount sourceAccount,
            BalanceAccount targetAccount,
            BigDecimal sourceAmount,
            BigDecimal targetAmount
    ) {
        sourceAccount.consumeReserved(sourceAmount);
        targetAccount.creditAvailable(targetAmount);

        String reference = "conversion:" + conversionId;
        LedgerTransaction sourceTransaction = new LedgerTransaction(
                reference + ":source",
                sourceAccount.getId(),
                sourceAmount,
                sourceAccount.getAssetCode(),
                sourceAccount.getNetwork(),
                reference,
                LedgerTransactionType.CONVERSION
        );
        sourceTransaction.addEntry(new LedgerEntry(
                sourceAccount,
                sourceAccount.getMerchantLedgerAccountCode(),
                EntrySide.DEBIT,
                sourceAmount,
                sourceAccount.getAssetCode(), sourceAccount.getNetwork()
        ));
        sourceTransaction.addEntry(new LedgerEntry(
                null,
                "SYSTEM:FX_CLEARING:" + sourceAccount.getAssetCode() + networkSuffix(sourceAccount),
                EntrySide.CREDIT,
                sourceAmount,
                sourceAccount.getAssetCode(), sourceAccount.getNetwork()
        ));

        LedgerTransaction targetTransaction = new LedgerTransaction(
                reference + ":target",
                targetAccount.getId(),
                targetAmount,
                targetAccount.getAssetCode(),
                targetAccount.getNetwork(),
                reference,
                LedgerTransactionType.CONVERSION
        );
        targetTransaction.addEntry(new LedgerEntry(
                null,
                "SYSTEM:FX_CLEARING:" + targetAccount.getAssetCode() + networkSuffix(targetAccount),
                EntrySide.DEBIT,
                targetAmount,
                targetAccount.getAssetCode(), targetAccount.getNetwork()
        ));
        targetTransaction.addEntry(new LedgerEntry(
                targetAccount,
                targetAccount.getMerchantLedgerAccountCode(),
                EntrySide.CREDIT,
                targetAmount,
                targetAccount.getAssetCode(), targetAccount.getNetwork()
        ));

        assertBalancedForOneAsset(sourceTransaction.getEntries());
        assertBalancedForOneAsset(targetTransaction.getEntries());

        return List.of(
                transactionRepository.save(sourceTransaction),
                transactionRepository.save(targetTransaction)
        );
    }

    /**
     * Completes a successful payout: consumes the reservation and posts a balanced journal.
     * The caller must hold the balance-account lock and run in the callback transaction.
     */
    @Transactional
    public LedgerTransaction recordWithdrawal(
            UUID withdrawalId,
            BalanceAccount account,
            BigDecimal amount,
            String providerReference
    ) {
        account.consumeReserved(amount);

        LedgerTransaction transaction = new LedgerTransaction(
                "withdrawal:" + withdrawalId,
                account.getId(),
                amount,
                account.getAssetCode(),
                account.getNetwork(),
                providerReference,
                LedgerTransactionType.WITHDRAWAL
        );

        // A successful payout reduces the merchant liability and credits the payout clearing account.
        transaction.addEntry(new LedgerEntry(
                account,
                account.getMerchantLedgerAccountCode(),
                EntrySide.DEBIT,
                amount,
                account.getAssetCode(), account.getNetwork()
        ));
        transaction.addEntry(new LedgerEntry(
                null,
                "SYSTEM:PAYOUT_CLEARING:" + account.getAssetCode() + networkSuffix(account),
                EntrySide.CREDIT,
                amount,
                account.getAssetCode(), account.getNetwork()
        ));

        assertBalancedForOneAsset(transaction.getEntries());
        return transactionRepository.save(transaction);
    }

    @Transactional(readOnly = true)
    public List<LedgerEntryResponse> getEntriesForAccount(UUID accountId) {
        return entryRepository.findByBalanceAccount_IdOrderByCreatedAtDesc(accountId)
                .stream()
                .map(ledgerMapper::toEntryResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public LedgerTransactionResponse getTransaction(UUID transactionId) {
        LedgerTransaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Ledger transaction " + transactionId + " was not found."
                ));
        return ledgerMapper.toTransactionResponse(transaction);
    }

    @Transactional(readOnly = true)
    public LedgerTransaction findByIdempotencyKey(String idempotencyKey) {
        return transactionRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
    }

    private String networkSuffix(BalanceAccount account) {
        return account.getNetwork() == com.afrikaf.crypto_payment_system.account.AssetNetwork.NONE
                ? "" : ":" + account.getNetwork();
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
                .map(entry -> java.util.List.of(entry.getAssetCode(), entry.getNetwork()))
                .distinct()
                .count() == 1;

        if (!oneAsset || debits.compareTo(credits) != 0) {
            throw new IllegalStateException(
                    "Ledger transaction is not balanced for a single asset/network."
            );
        }
    }

}
