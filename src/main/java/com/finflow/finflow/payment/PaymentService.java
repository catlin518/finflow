package com.finflow.finflow.payment;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service 
public class PaymentService {
    private final PaymentRepository paymentRepository;
    private final PaymentTransactionService transactionService;

    public PaymentService(PaymentRepository paymentRepository, PaymentTransactionService transactionService) {
        this.paymentRepository = paymentRepository;
        this.transactionService = transactionService;
    }

    public Payment createPayment(Payment payment) {

        // 1. Check for idempotency key
        if (payment.getIdempotencyKey() == null || payment.getIdempotencyKey().isBlank()) {
            throw new IllegalArgumentException("Idempotency key cannot be null or blank.");
        }
        
        // 2. Check if a payment with the same idempotency key already exists
        Optional<Payment> existingPayment = paymentRepository.findByIdempotencyKey(payment.getIdempotencyKey());

        if (existingPayment.isPresent()) {
            return validateAndReturn(existingPayment.get(), payment);
        }
        // 3. Process the payment transaction
        try{
            return transactionService.processPayment(payment);
        } catch (DataIntegrityViolationException e) {

            //4. Recheck for existing payment in case of race condition
            Optional<Payment> retryPayment = paymentRepository.findByIdempotencyKey(payment.getIdempotencyKey());
            if (retryPayment.isPresent()) {
                return validateAndReturn(retryPayment.get(), payment);
            } 

            //5. Other database errors
            throw e;

        }

    }

    private Payment validateAndReturn(Payment existingPayment, Payment requested) {
        if (!existingPayment.getFromWalletId().equals(requested.getFromWalletId()) ||
            !existingPayment.getToWalletId().equals(requested.getToWalletId()) ||
            existingPayment.getAmount().compareTo(requested.getAmount()) != 0) {
            throw new IllegalArgumentException("A payment with the same idempotency key already exists but with different details.");
        }
        return existingPayment;
    }

}