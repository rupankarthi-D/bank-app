package com.example.bank.jpa.mapper;

import com.example.bank.*;
import com.example.bank.jpa.entity.*;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class BankMapper {

    public Account toDomain(AccountEntity entity, boolean includeTransactions) {
        UserEntity u = entity.getCustomer();
        Customer customer = new Customer(u.getId(), u.getName(), u.getEmail());

        List<Transaction> txs = includeTransactions
                ? entity.getTransactions().stream().map(this::toDomain).toList()
                : List.of();

        double extra = (entity instanceof CurrentAccountEntity cae && cae.getOverdraftLimit() != null)
                ? cae.getOverdraftLimit()
                : 0.0;

        return Account.rehydrate(
                entity.getAccountType(),
                entity.getAccountNumber(),
                customer,
                entity.getBalance(),
                extra,
                txs
        );
    }

    public Transaction toDomain(TransactionEntity entity) {
        return new Transaction(
                entity.getAccount() != null ? entity.getAccount().getAccountNumber() : null,
                entity.getType(),
                entity.getAmount(),
                entity.getBalanceAfter(),
                entity.getDescription(),
                entity.getCreatedAt() != null ? entity.getCreatedAt() : LocalDateTime.now()
        );
    }

    public TransactionEntity toNewTransactionEntity(Transaction tx, AccountEntity account) {
        TransactionEntity e = new TransactionEntity();
        e.setAccount(account);
        e.setType(tx.getType());
        e.setAmount(tx.getAmount());
        e.setBalanceAfter(tx.getBalanceAfter());
        e.setDescription(tx.getDescription());
        e.setCreatedAt(tx.getTimestamp() != null ? tx.getTimestamp() : LocalDateTime.now());
        return e;
    }

    public UserEntity toUserEntity(Customer customer) {
        return new UserEntity(customer.getCustomerID(), customer.getName(), customer.getEmail());
    }
}
