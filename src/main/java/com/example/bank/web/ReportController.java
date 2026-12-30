package com.example.bank.web;

import com.example.bank.AccountType;
import com.example.bank.BankService;
import com.example.bank.Transaction;
import com.example.bank.jpa.entity.TransactionEntity;
import com.example.bank.service.JpaBankingService;
import com.example.bank.web.dto.AccountDto;
import com.example.bank.web.dto.PageResponse;
import com.example.bank.web.dto.TransactionDto;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final BankService service;
    private final JpaBankingService jpa;

    public ReportController(BankService service,
                            ObjectProvider<JpaBankingService> jpaProvider) {
        this.service = service;
        this.jpa = jpaProvider.getIfAvailable();
    }

    @GetMapping("/high-value")
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public List<AccountDto> highValue(@RequestParam(name = "threshold", defaultValue = "0") double threshold) {
        var accounts = (jpa != null)
                ? jpa.getHighValueAccounts(threshold)
                : service.getHighValueAccounts(threshold);
        return accounts.stream().map(AccountDto::from).toList();
    }

    @GetMapping("/totals-by-type")
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public Map<AccountType, Double> totalsByType() {
        return (jpa != null)
                ? jpa.getTotalBalanceByAccountType()
                : service.getTotalBalanceByAccountType();
    }

    @GetMapping("/deposits-by-type")
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public Map<AccountType, Double> depositsByType() {
        return (jpa != null)
                ? jpa.getTotalDepositsByAccountType()
                : service.getTotalDepositsByAccountType();
    }

    /**
     * Two modes:
     *   ?n=3            → Phase 8 shape: flat list of top-N (backward compatible)
     *   ?page=0&size=20 → new paged shape (PageResponse)
     */
    @GetMapping("/top-transactions")
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public Object topTransactions(
            @RequestParam(name = "n", required = false) Integer n,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", defaultValue = "20") int size) {

        if (page != null && jpa != null) {
            Pageable pageable = PageRequest.of(
                    Math.max(0, page),
                    Math.min(Math.max(1, size), 100));
            Page<TransactionEntity> p = jpa.getTopTransactionsPage(pageable);
            return PageResponse.from(p, TransactionDto::fromEntity);
        }

        int limit = n != null ? n : 5;
        if (jpa != null) {
            return jpa.getTopTransactions(limit).stream()
                    .map(TransactionDto::fromEntity)
                    .toList();
        }
        List<Transaction> txs = service.getTopTransactions(limit);
        return IntStream.range(0, txs.size())
                .mapToObj(i -> TransactionDto.from(txs.get(i), i + 1L))
                .toList();
    }

    @GetMapping("/top-customers")
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public List<String> topCustomers(@RequestParam(name = "n", defaultValue = "5") int n) {
        return (jpa != null)
                ? jpa.getTopCustomersByBalance(n)
                : service.getTopCustomersByBalance(n);
    }
}
