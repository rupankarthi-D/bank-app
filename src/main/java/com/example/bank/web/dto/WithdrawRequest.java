package com.example.bank.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record WithdrawRequest(
        @NotBlank(message = "Account number is required") String accountNumber,
        @NotNull(message = "Amount is required") @Positive(message = "Amount must be positive") Double amount
) {
}
