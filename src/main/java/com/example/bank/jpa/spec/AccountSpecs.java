package com.example.bank.jpa.spec;

import com.example.bank.jpa.entity.AccountEntity;
import com.example.bank.jpa.entity.CurrentAccountEntity;
import com.example.bank.jpa.entity.SavingsAccountEntity;
import org.springframework.data.jpa.domain.Specification;

public class AccountSpecs {

    public static Specification<AccountEntity> hasType(String type) {
        if (type == null || type.isBlank()) {
            return Specification.where(null);
        }
        String normalized = type.trim().toUpperCase();
        if ("SAVINGS".equals(normalized)) {
            return (root, q, cb) -> cb.equal(root.type(), SavingsAccountEntity.class);
        }
        if ("CURRENT".equals(normalized)) {
            return (root, q, cb) -> cb.equal(root.type(), CurrentAccountEntity.class);
        }
        // Unknown type returns no rows instead of silently defaulting to CURRENT.
        return (root, q, cb) -> cb.disjunction();
    }

    public static Specification<AccountEntity> hasCustomer(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            return Specification.where(null);
        }
        return (root, q, cb) -> cb.equal(root.get("customer").get("id"), customerId);
    }

    public static Specification<AccountEntity> minBalance(Double min) {
        if (min == null) {
            return Specification.where(null);
        }
        return (root, q, cb) -> cb.ge(root.get("balance"), min);
    }

    public static Specification<AccountEntity> searchNumber(String term) {
        if (term == null || term.isBlank()) {
            return Specification.where(null);
        }
        String like = "%" + term.toLowerCase() + "%";
        return (root, q, cb) -> cb.like(cb.lower(root.get("accountNumber")), like);
    }
}
