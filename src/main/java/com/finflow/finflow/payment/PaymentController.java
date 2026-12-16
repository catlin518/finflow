package com.finflow.finflow.payment;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/*
 * PaymentController (boundary layer)
 *
 * HTTP request (JSON body + Idempotency-Key header)
 *        |
 *        v
 * CreatePaymentRequest (DTO: only fromWalletId, toWalletId, amount)
 *        |
 *        v  convert DTO -> Payment entity (status = PENDING)
 * PaymentService (idempotency check, no @Transactional)
 *        |
 *        v
 * PaymentTransactionService (@Transactional: validate, lock, debit/credit, save)
 */
@RestController
@RequestMapping("/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<Payment> createPayment(
            //DTO: only fromWalletId, toWalletId, amount
            //Idempotency-Key header for idempotent requests
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody CreatePaymentRequest request) {

        Payment payment = new Payment(
            request.fromWalletId(),
            request.toWalletId(),
            request.amount(),
            idempotencyKey
        );

        Payment createdPayment = paymentService.createPayment(payment);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdPayment);
    }
}