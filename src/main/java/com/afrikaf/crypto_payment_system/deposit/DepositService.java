package com.afrikaf.crypto_payment_system.deposit;

import com.afrikaf.crypto_payment_system.account.AssetNetwork;

import com.afrikaf.crypto_payment_system.deposit.mapper.DepositMapper;
import lombok.RequiredArgsConstructor;

import com.afrikaf.crypto_payment_system.account.AssetType;
import com.afrikaf.crypto_payment_system.account.BalanceAccount;
import com.afrikaf.crypto_payment_system.account.BalanceAccountRepository;
import com.afrikaf.crypto_payment_system.common.exception.ConflictException;
import com.afrikaf.crypto_payment_system.common.exception.ResourceNotFoundException;
import com.afrikaf.crypto_payment_system.deposit.dto.DepositRequest;
import com.afrikaf.crypto_payment_system.deposit.dto.DepositResponse;
import com.afrikaf.crypto_payment_system.ledger.LedgerService;
import com.afrikaf.crypto_payment_system.ledger.LedgerTransaction;
import com.afrikaf.crypto_payment_system.ledger.LedgerTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;

@RequiredArgsConstructor
@Service
public class DepositService {

    private final BalanceAccountRepository accountRepository;
    private final LedgerTransactionRepository transactionRepository;
    private final LedgerService ledgerService;
    private final DepositMapper depositMapper;


    @Transactional
    public DepositResponse deposit(UUID accountId, DepositRequest request) {
        String idempotencyKey = request.idempotencyKey().trim();

        // Fast path for a retry after the original request has already committed.
        LedgerTransaction existing = transactionRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing != null) {
            return replayIfSameRequest(existing, accountId, request);
        }

        // Lock the account row so two concurrent deposits update its balance serially.
        BalanceAccount account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Balance account " + accountId + " was not found."));

        // Check again after acquiring the account lock to catch a concurrent retry.
        existing = transactionRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing != null) {
            return replayIfSameRequest(existing, accountId, request);
        }

        if (AssetNetwork.resolve(account.getAssetCode(), request.network()) != account.getNetwork()) {
            throw new IllegalArgumentException("Deposit network does not match account network.");
        }
        BigDecimal amount = normaliseAndValidateAmount(account, request.amount());
        LedgerTransaction transaction = ledgerService.recordDeposit(
                account,
                amount,
                idempotencyKey,
                cleanExternalReference(request.externalReference())
        );

        // The account is managed by JPA; its changed balance is committed with the journal rows.
        return depositMapper.toResponse(transaction, account, false);
    }

    private DepositResponse replayIfSameRequest(
            LedgerTransaction existing,
            UUID requestedAccountId,
            DepositRequest request
    ) {
        boolean sameRequest = existing.getType() == com.afrikaf.crypto_payment_system.ledger.LedgerTransactionType.DEPOSIT
                && existing.getNetwork() == AssetNetwork.resolve(existing.getAssetCode(), request.network())
                && existing.getBalanceAccountId().equals(requestedAccountId)
                && existing.getAmount().compareTo(request.amount()) == 0
//                && equalNullable(existing.getExternalReference(), cleanExternalReference(request.externalReference())
                && Objects.equals(existing.getExternalReference(), cleanExternalReference(request.externalReference())
        );

        if (!sameRequest) {
            throw new ConflictException("This idempotencyKey has already been used for a different deposit request.");
        }

        BalanceAccount account = accountRepository.findById(existing.getBalanceAccountId())
                .orElseThrow(() -> new ResourceNotFoundException("Balance account " + existing.getBalanceAccountId() + " was not found."));
        return depositMapper.toResponse(existing, account, true);
    }

    private BigDecimal normaliseAndValidateAmount(BalanceAccount account, BigDecimal amount) {
        int allowedScale = account.getAssetType() == AssetType.FIAT ? 2 : 8;
        try {
            // RoundingMode.UNNECESSARY to   reject excess precision instead of silently rounding money.
            return amount.setScale(allowedScale, RoundingMode.UNNECESSARY).setScale(8, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException(
                    account.getAssetType() == AssetType.FIAT
                            ? "Fiat amounts support at most 2 decimal places in this starter."
                            : "Stablecoin amounts support at most 8 decimal places in this starter."
            );
        }
    }

    private String cleanExternalReference(String externalReference) {
        return externalReference == null || externalReference.isBlank() ? null : externalReference.trim();
    };

}
