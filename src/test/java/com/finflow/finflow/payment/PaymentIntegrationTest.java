/* Verify the correctness of business logic through integration testing. */
package com.finflow.finflow.payment;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.finflow.finflow.wallet.Wallet;
import com.finflow.finflow.wallet.WalletRepository;

import net.bytebuddy.asm.Advice.OffsetMapping.Factory.Illegal;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.assertNotNull;


@Testcontainers
@SpringBootTest
class PaymentIntegrationTest {

    //1.set up a PostgreSQL container for testing
    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17");

    //2.dependency Injection
    @Autowired 
    private WalletRepository walletRepository;
    @Autowired 
    private PaymentRepository paymentRepository;
    @Autowired 
    private PaymentService paymentService;

    //3.Test database container
    @Test
    void shouldStartPostgreSQLContainer() {
        assertTrue(postgres.isRunning());
    }

    //4.Test successful payment
    @Test 
    void shouldTransferMoneySuccessfully() {
        // Arrange
        //create two wallets with initial balances
        //save them to the database
        Wallet walletA = new Wallet();
        walletA.setBalance(new BigDecimal("100.00"));

        Wallet walletB = new Wallet();
        walletB.setBalance(new BigDecimal("200.00"));

        walletA = walletRepository.save(walletA);
        walletB = walletRepository.save(walletB);

        //create a payment request
        Payment paymentRequest = new Payment(
            walletA.getId(),
            walletB.getId(),
            new BigDecimal("20.00"),
            "test-006"
        );


        // Act
        Payment paymentResult = paymentService.createPayment(paymentRequest);

        
        // Assert
        //1. verify the payment status
        assertEquals(PaymentStatus.APPROVED, paymentResult.getStatus());

        // 2. verify the payment save in the database
        Payment savedPayment = paymentRepository.findById(paymentResult.getId()).orElseThrow();
        assertEquals(paymentResult.getId(), savedPayment.getId());


        //check two wallets' balances after the payment
        Wallet updatedWalletA = walletRepository.findById(walletA.getId()).orElseThrow();
        Wallet updatedWalletB = walletRepository.findById(walletB.getId()).orElseThrow();
        assertEquals(new BigDecimal("80.00"), updatedWalletA.getBalance());
        assertEquals(new BigDecimal("220.00"), updatedWalletB.getBalance());



    }


    //5.Test insufficient balance
    @Test 
    void shouldRejectPaymentWhenInsufficientBalance() {
        // Arrange
        Wallet walletA = new Wallet();
        walletA.setBalance(new BigDecimal("10.00"));

        Wallet walletB = new Wallet();
        walletB.setBalance(new BigDecimal("200.00"));

        walletA = walletRepository.save(walletA);
        walletB = walletRepository.save(walletB);

        Payment paymentRequest = new Payment(
            walletA.getId(),
            walletB.getId(),
            new BigDecimal("20.00"),
            "test-007"
        );

        // Act & Assert
        //check throw out exception when insufficient balance
        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class, () -> {
            paymentService.createPayment(paymentRequest);
        });
        assertEquals("Insufficient balance in the fromWallet.", exception.getMessage());

        //check two wallets' balances remain unchanged after the failed payment
        Wallet updatedWalletA = walletRepository.findById(walletA.getId()).orElseThrow();
        Wallet updatedWalletB = walletRepository.findById(walletB.getId()).orElseThrow();
        assertEquals(new BigDecimal("10.00"), updatedWalletA.getBalance());
        assertEquals(new BigDecimal("200.00"), updatedWalletB.getBalance());

        //check no payment record is created in the database
        assertTrue(paymentRepository.findByIdempotencyKey("test-007").isEmpty());

    }

    //6.Test concurrent overdraft prevention
    @Test
    void shouldPreventConcurrentOverdraft() throws Exception{
        // Arrange:prepare three wallets with initial balances
        Wallet walletA = new Wallet();
        walletA.setBalance(new BigDecimal("100.00"));
        Wallet walletB = new Wallet();
        walletB.setBalance(new BigDecimal("200.00"));
        Wallet walletC = new Wallet();
        walletC.setBalance(new BigDecimal("300.00"));

        walletA = walletRepository.save(walletA);
        walletB = walletRepository.save(walletB);
        walletC = walletRepository.save(walletC);

        Payment paymentRequest1 = new Payment(
            walletA.getId(),
            walletB.getId(),
            new BigDecimal("80.00"),
            "concurrent-001"
        );

        Payment paymentRequest2 = new Payment(
            walletA.getId(),
            walletC.getId(),
            new BigDecimal("80.00"),
            "concurrent-002"
        );

        //Act:execute two concurrent payment requests with different idempotency keys
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);

        Future<Payment> future1 = executor.submit(() -> {
            latch.await();
            return paymentService.createPayment(paymentRequest1);
        });

        Future<Payment> future2 = executor.submit(() -> {
            latch.await();
            return paymentService.createPayment(paymentRequest2);
        });

        latch.countDown();

        //Assert:verify the results
        int successCount = 0;
        int failureCount = 0;

        Payment successfulPayment = null;
        for(Future<Payment> future : List.of(future1, future2)) {
            try {
                Payment result = future.get(10, TimeUnit.SECONDS);
                
                assertEquals(PaymentStatus.APPROVED, result.getStatus());
                successCount++;
                successfulPayment = result;
            } catch (ExecutionException e) {
                assertInstanceOf(IllegalArgumentException.class, e.getCause());

                assertEquals("Insufficient balance in the fromWallet.", e.getCause().getMessage());

                failureCount++;
            } 
        }

        assertEquals(1, successCount);
        assertEquals(1, failureCount);

        // Verify the final balances of the wallets
        Wallet updatedWalletA = walletRepository.findById(walletA.getId()).orElseThrow();
        Wallet updatedWalletB = walletRepository.findById(walletB.getId()).orElseThrow();
        Wallet updatedWalletC = walletRepository.findById(walletC.getId()).orElseThrow();


        assertNotNull(successfulPayment);

        assertEquals(new BigDecimal("20.00"), updatedWalletA.getBalance());
        if (successfulPayment.getToWalletId().equals(walletB.getId())) {
            assertEquals(new BigDecimal("280.00"), updatedWalletB.getBalance());
            assertEquals(new BigDecimal("300.00"), updatedWalletC.getBalance());
        } else {
            assertEquals(walletC.getId(), successfulPayment.getToWalletId());
            assertEquals(new BigDecimal("200.00"), updatedWalletB.getBalance());
            assertEquals(new BigDecimal("380.00"), updatedWalletC.getBalance());
            
        }

    }

    @Test
    void shouldPreventDuplicateConcurrentPayments() throws Exception {
        // Arrange: prepare a wallet with initial balance
        Wallet walletA = new Wallet();
        walletA.setBalance(new BigDecimal("100.00"));
        Wallet walletB = new Wallet();
        walletB.setBalance(new BigDecimal("200.00"));

        walletA = walletRepository.save(walletA);
        walletB = walletRepository.save(walletB);

        Payment paymentRequest1 = new Payment(
            walletA.getId(),
            walletB.getId(),
            new BigDecimal("20.00"),
            "duplicate-001"
        );

        Payment paymentRequest2 = new Payment(
            walletA.getId(),
            walletB.getId(),
            new BigDecimal("20.00"),
            "duplicate-001" // Same idempotency key
        );

        // Act: execute two concurrent payment requests with the same idempotency key
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch latch = new CountDownLatch(1);

        Future<Payment> future1 = executor.submit(() -> {
            latch.await();
            return paymentService.createPayment(paymentRequest1);
        });

        Future<Payment> future2 = executor.submit(() -> {
            latch.await();
            return paymentService.createPayment(paymentRequest2);
        });

        latch.countDown();

        // Assert: verify the results
        Payment result1 = future1.get(10, TimeUnit.SECONDS);
        Payment result2 = future2.get(10, TimeUnit.SECONDS);

        assertEquals(result1.getId(), result2.getId());
        assertEquals(PaymentStatus.APPROVED, result1.getStatus());
        assertEquals(PaymentStatus.APPROVED, result2.getStatus());

        // Assert: the final balances of the wallets
        Wallet updatedWalletA = walletRepository.findById(walletA.getId()).orElseThrow();
        Wallet updatedWalletB = walletRepository.findById(walletB.getId()).orElseThrow();

        assertEquals(0, updatedWalletA.getBalance().compareTo(new BigDecimal("80.00")));
        assertEquals(0, updatedWalletB.getBalance().compareTo(new BigDecimal("220.00")));

        // Assert: Verify that the payment is saved in the database only once
        Payment savedPayment = paymentRepository.findByIdempotencyKey("duplicate-001").orElseThrow();
        assertEquals(result1.getId(), savedPayment.getId());
        assertEquals(PaymentStatus.APPROVED, savedPayment.getStatus());
    }
}