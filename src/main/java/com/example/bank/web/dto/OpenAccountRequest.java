package com.example.bank.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record OpenAccountRequest(
        @NotNull(message = "Customer is required") @Valid CustomerDto customer,
        @NotBlank(message = "Account type is required") String accountType,
        @NotNull(message = "Initial deposit is required") @PositiveOrZero(message = "Initial deposit cannot be negative") Double initialDeposit,
        @PositiveOrZero(message = "Overdraft limit cannot be negative") Double overdraftLimit
) {
}
