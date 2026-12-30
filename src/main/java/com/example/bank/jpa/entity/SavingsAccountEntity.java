package com.example.bank.jpa.entity;

import com.example.bank.AccountType;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

@Entity
@DiscriminatorValue("SAVINGS")
public class SavingsAccountEntity extends AccountEntity {

    @Override
    public AccountType getAccountType() {
        return AccountType.SAVINGS;
    }
}
