package com.example.bank.web.dto;

import com.example.bank.Account;
import com.example.bank.CurrentAccount;

public record AccountDto(
        String accountNumber,
        String customerId,
        String customerName,
        String customerEmail,
        String accountType,
        double balance,
        Double overdraftLimit
) {
    public static AccountDto from(Account a) {
        Double overdraft = a instanceof CurrentAccount c ? c.getOverdraftLimit() : null;
        return new AccountDto(
                a.getAccountNumber(),
                a.getCustomer().getCustomerID(),
                a.getCustomer().getName(),
                a.getCustomer().getEmail(),
                a.getType().name(),
                a.getBalance(),
                overdraft
        );
    }
}
