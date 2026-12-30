package com.example.bank.jpa.entity;

import com.example.bank.AccountType;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

@Entity
@DiscriminatorValue("CURRENT")
public class CurrentAccountEntity extends AccountEntity {

    @Column(name = "overdraft_limit")
    private Double overdraftLimit;

    @Override
    public AccountType getAccountType() {
        return AccountType.CURRENT;
    }

    public Double getOverdraftLimit() {
        return overdraftLimit;
    }

    public void setOverdraftLimit(Double overdraftLimit) {
        this.overdraftLimit = overdraftLimit;
    }
}
