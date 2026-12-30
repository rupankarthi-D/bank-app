package com.example.bank.web.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record CustomerDto(
        @NotBlank(message = "Customer id is required") String id,
        @NotBlank(message = "Customer name is required") String name,
        @NotBlank(message = "Customer email is required") @Email(message = "Enter a valid email") String email
) {
}
