package com.finflow.finflow.wallet;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;




// Controller: responsible for handling HTTP requests
@RestController
@RequestMapping("/wallets")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    // Create a new wallet for a user
    @PostMapping 
    @ResponseStatus(HttpStatus.CREATED)  
    public Wallet createWallet(@RequestBody Wallet wallet) {
        return walletService.createWallet(wallet);
    }

    // Read a wallet by its ID
    @GetMapping({"/{id}"})
    public Wallet getWalletById(@PathVariable Long id) {
        return walletService.getWalletById(id);
    }
    

}

