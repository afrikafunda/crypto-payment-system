package com.afrikaf.crypto_payment_system.merchant;

import lombok.RequiredArgsConstructor;

import com.afrikaf.crypto_payment_system.common.exception.ResourceNotFoundException;
import com.afrikaf.crypto_payment_system.merchant.dto.CreateMerchantRequest;
import com.afrikaf.crypto_payment_system.merchant.dto.MerchantResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@RequiredArgsConstructor
@Service
public class MerchantService {

    private final MerchantRepository merchantRepository;


    @Transactional
    public MerchantResponse create(CreateMerchantRequest request) {
        Merchant merchant = merchantRepository.save(new Merchant(request.name().trim()));
        return toResponse(merchant);
    }

    @Transactional(readOnly = true)
    public MerchantResponse get(UUID merchantId) {
        return toResponse(findEntity(merchantId));
    }

    public Merchant findEntity(UUID merchantId) {
        return merchantRepository.findById(merchantId)
                .orElseThrow(() -> new ResourceNotFoundException("Merchant " + merchantId + " was not found."));
    }

    private MerchantResponse toResponse(Merchant merchant) {
        return new MerchantResponse(merchant.getId(), merchant.getName(), merchant.getCreatedAt());
    }
}
