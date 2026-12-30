package com.example.bank.jpa.repository;

import com.example.bank.jpa.entity.TransactionEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TransactionJpaRepository extends JpaRepository<TransactionEntity, Long> {

    @Query("SELECT t FROM TransactionEntity t JOIN FETCH t.account ORDER BY t.amount DESC")
    List<TransactionEntity> findTopByAmountDesc(Pageable pageable);

    /** Paged statement of one account — JOIN FETCH avoids lazy init, countQuery required for Pageable. */
    @Query(value =
            "SELECT t FROM TransactionEntity t JOIN FETCH t.account a " +
            "WHERE a.accountNumber = :num ORDER BY t.id ASC",
           countQuery =
            "SELECT COUNT(t) FROM TransactionEntity t WHERE t.account.accountNumber = :num")
    Page<TransactionEntity> findByAccountNumberPaged(@Param("num") String num, Pageable pageable);

    /** Paged top-transactions across all accounts (Phase 2 report). */
    @Query(value =
            "SELECT t FROM TransactionEntity t JOIN FETCH t.account ORDER BY t.amount DESC",
           countQuery =
            "SELECT COUNT(t) FROM TransactionEntity t")
    Page<TransactionEntity> findTopByAmountPaged(Pageable pageable);
}
