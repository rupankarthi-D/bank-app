package com.example.bank.web;

import com.example.bank.Account;
import com.example.bank.AccountNotFoundException;
import com.example.bank.BankService;
import com.example.bank.InsufficientFundsException;
import com.example.bank.Transaction;
import com.example.bank.service.JpaBankingService;
import com.example.bank.web.dto.AccountDto;
import com.example.bank.web.dto.DepositRequest;
import com.example.bank.web.dto.TransactionDto;
import com.example.bank.web.dto.TransactionResult;
import com.example.bank.web.dto.TransferRequest;
import com.example.bank.web.dto.TransferResult;
import com.example.bank.web.dto.WithdrawRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final BankService service;
    private final JpaBankingService jpa;

    public TransactionController(BankService service,
                                 ObjectProvider<JpaBankingService> jpaProvider) {
        this.service = service;
        this.jpa = jpaProvider.getIfAvailable();
    }

    @PostMapping("/deposit")
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public TransactionResult deposit(@Valid @RequestBody DepositRequest req)
            throws AccountNotFoundException {
        if (jpa != null) {
            return jpa.deposit(req.accountNumber(), req.amount());
        }
        service.deposit(req.accountNumber(), req.amount());
        Account a = service.getAccount(req.accountNumber());
        List<Transaction> txs = a.getTransactions();
        return new TransactionResult(
                AccountDto.from(a),
                TransactionDto.from(txs.get(txs.size() - 1), txs.size()));
    }

    @PostMapping("/withdraw")
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public TransactionResult withdraw(@Valid @RequestBody WithdrawRequest req)
            throws AccountNotFoundException, InsufficientFundsException {
        if (jpa != null) {
            return jpa.withdraw(req.accountNumber(), req.amount());
        }
        service.withdraw(req.accountNumber(), req.amount());
        Account a = service.getAccount(req.accountNumber());
        List<Transaction> txs = a.getTransactions();
        return new TransactionResult(
                AccountDto.from(a),
                TransactionDto.from(txs.get(txs.size() - 1), txs.size()));
    }

    /** Idempotent via Idempotency-Key header. Retries return the original response. */
    @PostMapping("/transfer")
    @PreAuthorize("isAuthenticated()")
    public TransferResult transfer(
            @RequestHeader(value = "Idempotency-Key", required = false) String idemKey,
            @Valid @RequestBody TransferRequest req)
            throws AccountNotFoundException, InsufficientFundsException {
        if (jpa != null) {
            return jpa.transfer(req.fromAccount(), req.toAccount(), req.amount(), idemKey);
        }
        service.transfer(req.fromAccount(), req.toAccount(), req.amount());
        Account from = service.getAccount(req.fromAccount());
        Account to = service.getAccount(req.toAccount());
        List<Transaction> ftxs = from.getTransactions();
        List<Transaction> ttxs = to.getTransactions();
        return new TransferResult(
                AccountDto.from(from),
                AccountDto.from(to),
                TransactionDto.from(ftxs.get(ftxs.size() - 1), ftxs.size()),
                TransactionDto.from(ttxs.get(ttxs.size() - 1), ttxs.size()));
    }
}
