package com.afrikaf.crypto_payment_system.ledger;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {
    List<LedgerEntry> findByBalanceAccount_IdOrderByCreatedAtDesc(UUID accountId);
}
