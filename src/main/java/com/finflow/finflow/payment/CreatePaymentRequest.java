package com.finflow.finflow.payment;

import java.math.BigDecimal;

public record CreatePaymentRequest(
    Long fromWalletId,
    Long toWalletId,
    BigDecimal amount
) {}