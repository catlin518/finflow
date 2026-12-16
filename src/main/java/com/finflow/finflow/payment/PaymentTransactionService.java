package com.finflow.finflow.payment;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.finflow.finflow.exception.WalletNotFoundException;
import com.finflow.finflow.wallet.Wallet;
import com.finflow.finflow.wallet.WalletRepository;

@Service
public class PaymentTransactionService {
    private final PaymentRepository paymentRepository;
    private final WalletRepository walletRepository;


    public PaymentTransactionService(
    PaymentRepository paymentRepository,
    WalletRepository walletRepository
) {
    this.paymentRepository = paymentRepository;
    this.walletRepository = walletRepository;
}

    @Transactional 
    public Payment processPayment(Payment payment) {
         // 1. Validate that the fromWallet and toWallet exist
        if(payment.getFromWalletId() == null || payment.getToWalletId() == null) {
            throw new IllegalArgumentException("Wallet IDs cannot be null.");
        }

        if (payment.getAmount() == null) {
            throw new IllegalArgumentException("Payment amount cannot be null.");
        }
        
        
        // 2.Validate that the fromWallet and toWallet are not the same
        if (payment.getFromWalletId().equals(payment.getToWalletId())) {
            throw new IllegalArgumentException("From Wallet and To Wallet cannot be the same.");
        }

        // 3.Validate that the payment amount is greater than zero
        if(payment.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero.");
        }

        // 4. Find wallets
        Long firstWalletID = Math.min(payment.getFromWalletId(), payment.getToWalletId());
        Long secondWalletID = Math.max(payment.getFromWalletId(), payment.getToWalletId());

        // 5.Lock wallets in a consistent order to prevent deadlocks
        Wallet firstWallet = walletRepository.findByIdForUpdate(firstWalletID)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found with id: " + firstWalletID));
        Wallet secondWallet = walletRepository.findByIdForUpdate(secondWalletID)
                .orElseThrow(() -> new WalletNotFoundException("Wallet not found with id: " + secondWalletID));

        Wallet fromWallet;
        Wallet toWallet;
        
        if(payment.getFromWalletId().equals(firstWalletID)) {
            fromWallet = firstWallet;
            toWallet = secondWallet;
        } else {
            fromWallet = secondWallet;
            toWallet = firstWallet;
        }

        // 6. Validate balance
        if(fromWallet.getBalance().compareTo(payment.getAmount()) < 0) {
            throw new IllegalArgumentException("Insufficient balance in the fromWallet.");
        }

        // 7. Transfer
        fromWallet.debit(payment.getAmount());
        toWallet.credit(payment.getAmount());

        // 8. Payment successful
        payment.approve(); 

        // 9. Persist payment
        return paymentRepository.save(payment);
    }

}
