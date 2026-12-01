
package com.afrikaf.crypto_payment_system.account;

import lombok.RequiredArgsConstructor;

import com.afrikaf.crypto_payment_system.account.dto.BalanceAccountResponse;
import com.afrikaf.crypto_payment_system.account.dto.CreateBalanceAccountRequest;
import com.afrikaf.crypto_payment_system.common.exception.ConflictException;
import com.afrikaf.crypto_payment_system.common.exception.ResourceNotFoundException;
import com.afrikaf.crypto_payment_system.merchant.Merchant;
import com.afrikaf.crypto_payment_system.merchant.MerchantService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@RequiredArgsConstructor
@Service
public class AccountService {

    private final BalanceAccountRepository accountRepository;
    private final MerchantService merchantService;

    @Transactional
    public BalanceAccountResponse create(UUID merchantId, CreateBalanceAccountRequest request) {
        Merchant merchant = merchantService.findEntity(merchantId);

        if (accountRepository.existsByMerchant_IdAndAssetCode(
                merchantId, request.assetCode())) {
            throw new ConflictException(
                    "Merchant already has an account for " + request.assetCode() + "."
            );
        }

        BalanceAccount account = new BalanceAccount(
                merchant,
                request.assetCode(),
                request.assetType()
        );

        return toResponse(accountRepository.save(account));
    }

    @Transactional(readOnly = true)
    public BalanceAccountResponse get(UUID accountId) {
        return toResponse(findEntity(accountId));
    }

    @Transactional(readOnly = true)
    public List<BalanceAccountResponse> getForMerchant(UUID merchantId) {
        // Verify the merchant exists rather than returning an empty list for an unknown ID.
        merchantService.findEntity(merchantId);

        return accountRepository.findByMerchant_IdOrderByCreatedAtAsc(merchantId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    public BalanceAccount findEntity(UUID accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Balance account " + accountId + " was not found."
                ));
    }

    public BalanceAccountResponse toResponse(BalanceAccount account) {
        return new BalanceAccountResponse(
                account.getId(),
                account.getMerchant().getId(),
                account.getAssetCode(),
                account.getAssetType(),
                account.getAvailableBalance(),
                account.getReservedBalance(),
                account.getTotalBalance(),
                account.getCreatedAt()
        );
    }
}
