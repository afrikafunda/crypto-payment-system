package com.afrikaf.crypto_payment_system;

import com.afrikaf.crypto_payment_system.account.AccountService;
import com.afrikaf.crypto_payment_system.account.AssetType;
import com.afrikaf.crypto_payment_system.account.dto.BalanceAccountResponse;
import com.afrikaf.crypto_payment_system.account.dto.CreateBalanceAccountRequest;
import com.afrikaf.crypto_payment_system.deposit.DepositService;
import com.afrikaf.crypto_payment_system.deposit.dto.DepositRequest;
import com.afrikaf.crypto_payment_system.deposit.dto.DepositResponse;
import com.afrikaf.crypto_payment_system.ledger.LedgerService;
import com.afrikaf.crypto_payment_system.ledger.dto.LedgerTransactionResponse;
import com.afrikaf.crypto_payment_system.merchant.MerchantService;
import com.afrikaf.crypto_payment_system.merchant.dto.CreateMerchantRequest;
import com.afrikaf.crypto_payment_system.merchant.dto.MerchantResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class TaskOneFlowIntegrationTest {

    @Autowired
    private MerchantService merchantService;

    @Autowired
    private AccountService accountService;

    @Autowired
    private DepositService depositService;

    @Autowired
    private LedgerService ledgerService;

    @Test
    void depositCreditsTheRightAssetAndCreatesABalancedJournalAndIsIdempotent() {
        MerchantResponse merchant = merchantService.create(new CreateMerchantRequest("Demo Merchant"));
        BalanceAccountResponse zar = accountService.create(
                merchant.id(), new CreateBalanceAccountRequest("ZAR", AssetType.FIAT, null)
        );
        BalanceAccountResponse usdt = accountService.create(
                merchant.id(), new CreateBalanceAccountRequest("USDT", AssetType.STABLECOIN, "TRON")
        );

        DepositRequest depositRequest = new DepositRequest(
                new BigDecimal("1250.50"), "deposit-demo-001", "bank-ref-001"
        );
        DepositResponse first = depositService.deposit(zar.id(), depositRequest);

        assertEquals(0, first.availableBalance().compareTo(new BigDecimal("1250.50000000")));
        assertEquals(0, accountService.get(usdt.id()).availableBalance().compareTo(BigDecimal.ZERO));

        LedgerTransactionResponse journal = ledgerService.getTransaction(first.transactionId());
        assertEquals(2, journal.entries().size());
        assertEquals(1, journal.entries().stream().filter(entry -> entry.side().name().equals("DEBIT")).count());
        assertEquals(1, journal.entries().stream().filter(entry -> entry.side().name().equals("CREDIT")).count());
        assertTrue(journal.entries().stream().allMatch(entry -> entry.assetCode().equals("ZAR")));

        DepositResponse retry = depositService.deposit(zar.id(), depositRequest);
        assertTrue(retry.replayed());
        assertEquals(first.transactionId(), retry.transactionId());
        assertEquals(0, retry.availableBalance().compareTo(new BigDecimal("1250.50000000")));
    }

    @Test
    void stablecoinNetworkIsPartOfTheAccountIdentity() {
        MerchantResponse merchant = merchantService.create(new CreateMerchantRequest("Network Demo"));
        BalanceAccountResponse tron = accountService.create(
                merchant.id(), new CreateBalanceAccountRequest("USDT", AssetType.STABLECOIN, "TRON")
        );
        BalanceAccountResponse ethereum = accountService.create(
                merchant.id(), new CreateBalanceAccountRequest("USDT", AssetType.STABLECOIN, "ETHEREUM")
        );

        assertTrue(!tron.id().equals(ethereum.id()));
        assertEquals("USDT:TRON", tron.assetKey());
        assertEquals("USDT:ETHEREUM", ethereum.assetKey());
    }
}
