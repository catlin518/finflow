/*
PaymentController
        |
        v
PaymentService
  (No @Transactional)
        |
        | Check idempotencyKey
        | Find existing Payment
        |
        v
PaymentTransactionService
  (@Transactional)
        |
        | Validate payment
        | Lock wallets
        | Debit / Credit
        | Save Payment
        |
        v
      COMMIT
*/

package com.finflow.finflow.payment;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/payments")
public class PaymentController {
    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<Payment> createPayment(@RequestBody Payment payment) {
        Payment createdPayment = paymentService.createPayment(payment);
        return ResponseEntity.status(HttpStatus.CREATED).body(createdPayment);
    }    
}
