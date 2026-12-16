package com.finflow.finflow.wallet;

import org.springframework.stereotype.Service;
import com.finflow.finflow.exception.WalletNotFoundException; 

// Service: responsible for business logic
@Service
public class WalletService {
    private final WalletRepository walletRepository;

    public WalletService(WalletRepository walletRepository) {
        this.walletRepository = walletRepository;
    }

    // create and save a new wallet for a user
    public Wallet createWallet(Wallet wallet) {
        return walletRepository.save(wallet);
    }

    // retrieve a wallet by its ID
    public Wallet getWalletById(Long id) {
    return walletRepository.findById(id)
            .orElseThrow(() -> new WalletNotFoundException("Wallet not found with id: " + id));
    }
}
