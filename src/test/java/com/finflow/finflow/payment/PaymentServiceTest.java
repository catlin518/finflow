/*幂等性、重复支付、参数验证*/

package com.finflow.finflow.payment;

import java.util.Optional;
import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.junit.jupiter.api.Assertions.assertThrows;



import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

@ExtendWith(MockitoExtension.class)
public class PaymentServiceTest {
    @Mock 
    private PaymentRepository paymentRepository;
    @Mock
    private PaymentTransactionService paymentTransactionService;
    
    @InjectMocks 
    private PaymentService paymentService;

    @Test
    void shouldReturnExistingPaymentWithoutProcessingAgain(){
        //Arrange
        Payment existingPayment = mock(Payment.class);
        Payment requestedPayment = mock(Payment.class);

        //prepare mocks data and service
        when(requestedPayment.getIdempotencyKey()).thenReturn("test-001");
        when(paymentRepository.findByIdempotencyKey("test-001")).thenReturn(Optional.of(existingPayment));
        when(existingPayment.getFromWalletId()).thenReturn(1L);
        when(requestedPayment.getFromWalletId()).thenReturn(1L);
        when(existingPayment.getToWalletId()).thenReturn(2L);
        when(requestedPayment.getToWalletId()).thenReturn(2L);
        when(existingPayment.getAmount()).thenReturn(new BigDecimal("20.00"));
        when(requestedPayment.getAmount()).thenReturn(new BigDecimal("20.00"));

        // Act
        Payment result = paymentService.createPayment(requestedPayment);


        // vaildate existing payment and requested payment are the same
        assertSame(existingPayment, result);

        // Verify that processPayment was never called since the payment already exists
        verify(paymentTransactionService, never()).processPayment(any(Payment.class));
    }

    @Test 
    void shouldRejectSameKeyWithDifferentAmount(){
        //Arrange
        Payment existingPayment = mock(Payment.class);
        Payment requestedPayment = mock(Payment.class);

        //prepare mocks data and service
        when(requestedPayment.getIdempotencyKey()).thenReturn("test-001");
        when(paymentRepository.findByIdempotencyKey("test-001")).thenReturn(Optional.of(existingPayment));
        when(existingPayment.getFromWalletId()).thenReturn(1L);
        when(requestedPayment.getFromWalletId()).thenReturn(1L);
        when(existingPayment.getToWalletId()).thenReturn(2L);
        when(requestedPayment.getToWalletId()).thenReturn(2L);
        when(existingPayment.getAmount()).thenReturn(new BigDecimal("20.00"));
        when(requestedPayment.getAmount()).thenReturn(new BigDecimal("500.00"));

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            paymentService.createPayment(requestedPayment);
        });

        // Verify that processPayment was never called since the payment already exists
        verify(paymentTransactionService, never()).processPayment(any(Payment.class));
    }

    @Test
    void shouldProcessPaymentWhenKeyIsNew(){
        //Arrange
        Payment requestedPayment = mock(Payment.class);
        Payment processedPayment = mock(Payment.class);

        //prepare mocks data and service
        when(requestedPayment.getIdempotencyKey()).thenReturn("test-002");
        when(paymentRepository.findByIdempotencyKey("test-002")).thenReturn(Optional.empty());
        when(paymentTransactionService.processPayment(requestedPayment)).thenReturn(processedPayment);

        // Act
        Payment result = paymentService.createPayment(requestedPayment);

        // Assert
        assertSame(processedPayment, result);

        // Verify that processPayment was called since the payment is new
        verify(paymentTransactionService, times(1)).processPayment(requestedPayment);
    }
    
    @Test 
    void shouldRejectBlankIdempotencyKey(){
        //Arrange
        Payment requestedPayment = mock(Payment.class);

        //prepare mocks data and service
        when(requestedPayment.getIdempotencyKey()).thenReturn("   ");

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            paymentService.createPayment(requestedPayment);
        });

        // Verify that processPayment was never called since the idempotency key is invalid
        verify(paymentTransactionService, never()).processPayment(any(Payment.class));
    }

    @Test 
    void shouldRejectNullIdempotencyKey(){
        //Arrange
        Payment requestedPayment = mock(Payment.class);

        //prepare mocks data and service
        when(requestedPayment.getIdempotencyKey()).thenReturn(null);//can be delated because the default value is null

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            paymentService.createPayment(requestedPayment);
        });

        // Verify that processPayment was never called since the idempotency key is invalid
        verify(paymentTransactionService, never()).processPayment(any(Payment.class));
    }

    @Test 
    void shouldReturnExistingPaymentAfterDatabaseConflict(){
        //Arrange
        Payment requestedPayment = mock(Payment.class);
        Payment existingPayment = mock(Payment.class);

        //prepare mocks data and service
        when(requestedPayment.getIdempotencyKey()).thenReturn("test-006");

        //first query:not found
        //second query:found
        when(paymentRepository.findByIdempotencyKey("test-006"))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(existingPayment));

        //simulate database constraint violation
        when(paymentTransactionService.processPayment(requestedPayment))
            .thenThrow(new DataIntegrityViolationException("Duplicate idempotency key"));

        // Same payment details
        when(existingPayment.getFromWalletId()).thenReturn(1L);
        when(requestedPayment.getFromWalletId()).thenReturn(1L);

        when(existingPayment.getToWalletId()).thenReturn(2L);
        when(requestedPayment.getToWalletId()).thenReturn(2L);

        when(existingPayment.getAmount())
            .thenReturn(new BigDecimal("20.00"));

        when(requestedPayment.getAmount())
            .thenReturn(new BigDecimal("20.00"));
        
        // Act
        Payment result = paymentService.createPayment(requestedPayment);

        // Assert
        assertSame(existingPayment, result);

        // Verify that processPayment was called once
        verify(paymentTransactionService, times(1)).processPayment(requestedPayment);
        // Verify the Idempotency key in database
        verify(paymentRepository, times(2)).findByIdempotencyKey("test-006");

    }

    @Test
    void shouldRethrowExceptionWhenPaymentStillNotFound(){
        //Arrange
        Payment requestedPayment = mock(Payment.class);

        when(requestedPayment.getIdempotencyKey()).thenReturn("test-007");

        // Both queries return empty, even after the database exception
        when(paymentRepository.findByIdempotencyKey("test-007"))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.empty());

        // Simulate database constraint violation
        when(paymentTransactionService.processPayment(requestedPayment))
            .thenThrow(new DataIntegrityViolationException("Database constraint violation"));
        
        // Act & Assert
        assertThrows(DataIntegrityViolationException.class, () -> {
            paymentService.createPayment(requestedPayment);
        });

        verify(paymentTransactionService, times(1)).processPayment(requestedPayment);
        verify(paymentRepository, times(2)).findByIdempotencyKey("test-007");

    }

    @Test
    void shouldRejectDifferentAmountAfterDatabaseConflict(){
        //Arrange
        Payment requestedPayment = mock(Payment.class);
        Payment existingPayment = mock(Payment.class);

        //prepare mocks data and service
        when(requestedPayment.getIdempotencyKey()).thenReturn("test-008");

        //first query:not found
        //second query:found
        when(paymentRepository.findByIdempotencyKey("test-008"))
            .thenReturn(Optional.empty())
            .thenReturn(Optional.of(existingPayment));

        //simulate database constraint violation
        when(paymentTransactionService.processPayment(requestedPayment))
            .thenThrow(new DataIntegrityViolationException("Duplicate idempotency key"));

        // Different payment details
        when(existingPayment.getFromWalletId()).thenReturn(1L);
        when(requestedPayment.getFromWalletId()).thenReturn(1L);

        when(existingPayment.getToWalletId()).thenReturn(2L);
        when(requestedPayment.getToWalletId()).thenReturn(2L);

        when(existingPayment.getAmount())
            .thenReturn(new BigDecimal("20.00"));

        when(requestedPayment.getAmount())
            .thenReturn(new BigDecimal("50.00"));
        
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            paymentService.createPayment(requestedPayment);
        });

        verify(paymentTransactionService, times(1)).processPayment(requestedPayment);
        verify(paymentRepository, times(2)).findByIdempotencyKey("test-008");
    }
}
