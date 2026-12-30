package com.example.bank.web.dto;

import com.example.bank.Transaction;
import com.example.bank.jpa.entity.TransactionEntity;

public record TransactionDto(
        long id,
        String accountNumber,
        String type,
        double amount,
        double balanceAfter,
        String description,
        String createdAt
) {
    public static TransactionDto from(Transaction t, long id) {
        return new TransactionDto(
                id,
                t.getAccountNumber(),
                t.getType().name(),
                t.getAmount(),
                t.getBalanceAfter(),
                t.getDescription(),
                t.getTimestamp() != null ? t.getTimestamp().toString() : null
        );
    }

    public static TransactionDto fromEntity(TransactionEntity t) {
        return new TransactionDto(
                t.getId() != null ? t.getId() : 0L,
                t.getAccount() != null ? t.getAccount().getAccountNumber() : null,
                t.getType().name(),
                t.getAmount(),
                t.getBalanceAfter(),
                t.getDescription(),
                t.getCreatedAt() != null ? t.getCreatedAt().toString() : null
        );
    }
}
