package com.afrikaf.crypto_payment_system;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class CryptoPaymentSystemApplication {

    public static void main(String[] args) {
        SpringApplication.run(CryptoPaymentSystemApplication.class, args);
    }
}
