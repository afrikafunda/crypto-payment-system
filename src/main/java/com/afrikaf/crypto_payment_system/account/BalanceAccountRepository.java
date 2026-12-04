package com.afrikaf.crypto_payment_system.account;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BalanceAccountRepository extends JpaRepository<BalanceAccount, UUID> {

    boolean existsByMerchant_IdAndAssetCodeAndNetwork(UUID merchantId, AssetCode assetCode, AssetNetwork network);

    Optional<BalanceAccount> findByMerchant_IdAndAssetCodeAndNetwork(UUID merchantId, AssetCode assetCode, AssetNetwork network);

    List<BalanceAccount> findByMerchant_IdOrderByCreatedAtAsc(UUID merchantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from BalanceAccount account where account.id = :accountId")
    Optional<BalanceAccount> findByIdForUpdate(@Param("accountId") UUID accountId);
}
