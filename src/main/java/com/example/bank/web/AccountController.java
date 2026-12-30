package com.example.bank.web;

import com.example.bank.Account;
import com.example.bank.AccountNotFoundException;
import com.example.bank.BankService;
import com.example.bank.Customer;
import com.example.bank.jpa.entity.AccountEntity;
import com.example.bank.jpa.entity.TransactionEntity;
import com.example.bank.jpa.mapper.BankMapper;
import com.example.bank.service.JpaBankingService;
import com.example.bank.web.dto.AccountDto;
import com.example.bank.web.dto.OpenAccountRequest;
import com.example.bank.web.dto.PageResponse;
import com.example.bank.web.dto.PatchAccountRequest;
import com.example.bank.web.dto.TransactionDto;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.IntStream;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final BankService service;
    private final JpaBankingService jpa;
    private final BankMapper mapper;

    public AccountController(BankService service,
                             ObjectProvider<JpaBankingService> jpaProvider,
                             BankMapper mapper) {
        this.service = service;
        this.jpa = jpaProvider.getIfAvailable();
        this.mapper = mapper;
    }

    // ── LIST — paged + filtered ─────────────────────────────────────────────
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public PageResponse<AccountDto> list(
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "customerId", required = false) String customerId,
            @RequestParam(name = "minBalance", required = false) Double minBalance,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size,
            @RequestParam(name = "sort", defaultValue = "accountNumber,asc") String sort) {

        if (jpa == null) {
            List<AccountDto> all = service.getAllAccounts().stream()
                    .map(AccountDto::from)
                    .toList();
            return new PageResponse<>(all, 0, all.size(), all.size(), 1, true, true);
        }

        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(Math.max(1, size), 100),
                parseSort(sort));
        Page<AccountEntity> p = jpa.findAccountsPaged(type, customerId, minBalance, search, pageable);
        return PageResponse.from(p, e -> AccountDto.from(mapper.toDomain(e, false)));
    }

    // ── GET one ─────────────────────────────────────────────────────────────
    @GetMapping("/{number}")
    @PreAuthorize("isAuthenticated()")
    public AccountDto get(@PathVariable("number") String number) throws AccountNotFoundException {
        Account a = (jpa != null) ? jpa.getAccount(number) : service.getAccount(number);
        return AccountDto.from(a);
    }

    // ── STATEMENT — paged ───────────────────────────────────────────────────
    @GetMapping("/{number}/transactions")
    @PreAuthorize("isAuthenticated()")
    public PageResponse<TransactionDto> transactions(
            @PathVariable("number") String number,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) throws AccountNotFoundException {

        if (jpa == null) {
            var txs = service.getStatement(number);
            List<TransactionDto> content = IntStream.range(0, txs.size())
                    .mapToObj(i -> TransactionDto.from(txs.get(i), i + 1L))
                    .toList();
            return new PageResponse<>(content, 0, content.size(), content.size(), 1, true, true);
        }

        Pageable pageable = PageRequest.of(
                Math.max(0, page),
                Math.min(Math.max(1, size), 100),
                Sort.by(Sort.Direction.ASC, "id"));
        Page<TransactionEntity> p = jpa.getStatementPage(number, pageable);
        return PageResponse.from(p, TransactionDto::fromEntity);
    }

    // ── CREATE ──────────────────────────────────────────────────────────────
    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public ResponseEntity<AccountDto> open(@Valid @RequestBody OpenAccountRequest req) {
        Customer c = new Customer(
                req.customer().id().trim(),
                req.customer().name().trim(),
                req.customer().email().trim());
        String type = req.accountType().trim().toUpperCase();
        double overdraft = req.overdraftLimit() == null ? 0.0 : req.overdraftLimit();

        Account a;
        if (jpa != null) {
            a = switch (type) {
                case "SAVINGS" -> jpa.openSavingsAccount(c, req.initialDeposit());
                case "CURRENT" -> jpa.openCurrentAccount(c, req.initialDeposit(), overdraft);
                default -> throw new IllegalArgumentException("Unknown accountType: " + req.accountType());
            };
        } else {
            a = switch (type) {
                case "SAVINGS" -> service.openSavingsAccount(c, req.initialDeposit());
                case "CURRENT" -> service.openCurrentAccount(c, req.initialDeposit(), overdraft);
                default -> throw new IllegalArgumentException("Unknown accountType: " + req.accountType());
            };
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(AccountDto.from(a));
    }

    // ── PATCH ───────────────────────────────────────────────────────────────
    @PatchMapping("/{number}")
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public AccountDto patch(@PathVariable("number") String number,
                            @RequestBody PatchAccountRequest req)
            throws AccountNotFoundException {
        if (jpa == null) {
            throw new IllegalStateException("PATCH requires bank.repository=jpa");
        }
        return AccountDto.from(jpa.patchAccount(number, req.overdraftLimit()));
    }

    // ── DELETE ──────────────────────────────────────────────────────────────
    @DeleteMapping("/{number}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable("number") String number)
            throws AccountNotFoundException {
        if (jpa == null) {
            throw new IllegalStateException("DELETE requires bank.repository=jpa");
        }
        jpa.deleteAccount(number);
        return ResponseEntity.noContent().build();
    }

    // ── APPLY INTEREST ──────────────────────────────────────────────────────
    @PostMapping("/{number}/interest")
    @PreAuthorize("hasAnyRole('ADMIN','TELLER')")
    public AccountDto applyInterest(@PathVariable("number") String number) throws AccountNotFoundException {
        if (jpa != null) {
            return AccountDto.from(jpa.applyInterest(number));
        }
        service.applyInterest(number);
        return AccountDto.from(service.getAccount(number));
    }

    // ── sort parser ─────────────────────────────────────────────────────────
    private static Sort parseSort(String s) {
        if (s == null || s.isBlank()) {
            return Sort.by(Sort.Direction.ASC, "accountNumber");
        }
        String[] parts = s.split(",");
        String property = parts[0].trim();
        if (parts.length == 2) {
            return Sort.by(Sort.Direction.fromString(parts[1].trim()), property);
        }
        return Sort.by(Sort.Direction.ASC, property);
    }
}
