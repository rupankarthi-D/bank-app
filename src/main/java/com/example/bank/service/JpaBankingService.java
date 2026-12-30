package com.example.bank.service;

import com.example.bank.*;
import com.example.bank.jpa.entity.*;
import com.example.bank.jpa.mapper.BankMapper;
import com.example.bank.jpa.repository.AccountJpaRepository;
import com.example.bank.jpa.repository.TransactionJpaRepository;
import com.example.bank.jpa.repository.UserJpaRepository;
import com.example.bank.jpa.spec.AccountSpecs;
import com.example.bank.web.dto.AccountDto;
import com.example.bank.web.dto.TransactionDto;
import com.example.bank.web.dto.TransactionResult;
import com.example.bank.web.dto.TransferResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
@ConditionalOnProperty(name = "bank.repository", havingValue = "jpa", matchIfMissing = true)
public class JpaBankingService {

    private static final String TRANSFER_ENDPOINT = "POST /api/transactions/transfer";

    private final AccountJpaRepository accountRepo;
    private final TransactionJpaRepository txRepo;
    private final UserJpaRepository userRepo;
    private final BankMapper mapper;
    private final IdempotencyService idempotency;
    private final ObjectMapper json;

    public JpaBankingService(AccountJpaRepository accountRepo,
                             TransactionJpaRepository txRepo,
                             UserJpaRepository userRepo,
                             BankMapper mapper,
                             IdempotencyService idempotency,
                             ObjectMapper json) {
        this.accountRepo = accountRepo;
        this.txRepo = txRepo;
        this.userRepo = userRepo;
        this.mapper = mapper;
        this.idempotency = idempotency;
        this.json = json;
    }

    // ── Account CRUD (Phase 9/10) ───────────────────────────────────────────

    public Account openSavingsAccount(Customer customer, double initialDeposit) {
        validateScale(initialDeposit, "Initial deposit");
        syncAccountCounter();
        SavingsAccount domain = new SavingsAccount(customer, initialDeposit);
        UserEntity user = ensureUser(customer);

        SavingsAccountEntity entity = new SavingsAccountEntity();
        entity.setAccountNumber(domain.getAccountNumber());
        entity.setCustomer(user);
        entity.setBalance(domain.getBalance());
        entity.setCreatedAt(LocalDateTime.now());
        accountRepo.saveAndFlush(entity);

        persistTransactions(domain.getTransactions(), entity);
        return domain;
    }

    public Account openCurrentAccount(Customer customer, double initialDeposit, double overdraftLimit) {
        validateScale(initialDeposit, "Initial deposit");
        validateScale(overdraftLimit, "Overdraft limit");
        syncAccountCounter();
        CurrentAccount domain = new CurrentAccount(customer, initialDeposit, overdraftLimit);
        UserEntity user = ensureUser(customer);

        CurrentAccountEntity entity = new CurrentAccountEntity();
        entity.setAccountNumber(domain.getAccountNumber());
        entity.setCustomer(user);
        entity.setBalance(domain.getBalance());
        entity.setOverdraftLimit(domain.getOverdraftLimit());
        entity.setCreatedAt(LocalDateTime.now());
        accountRepo.saveAndFlush(entity);

        persistTransactions(domain.getTransactions(), entity);
        return domain;
    }

    @Transactional(readOnly = true)
    public Account getAccount(String accountNumber) throws AccountNotFoundException {
        AccountEntity entity = accountRepo.findWithDetailsByAccountNumber(accountNumber)
                .orElseThrow(() -> new AccountNotFoundException(accountNumber));
        return mapper.toDomain(entity, true);
    }

    @Transactional(readOnly = true)
    public List<Account> getAllAccounts() {
        return accountRepo.findAllWithDetails().stream()
                .map(e -> mapper.toDomain(e, true))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Transaction> getStatement(String accountNumber) throws AccountNotFoundException {
        return getAccount(accountNumber).getTransactions();
    }

    // ── Phase 9 mutations (pessimistic lock) ────────────────────────────────

    public TransactionResult deposit(String accountNumber, double amount)
            throws AccountNotFoundException {
        validateScale(amount, "Amount");
        AccountEntity entity = lockAndLoad(accountNumber);
        Account domain = mapper.toDomain(entity, false);
        domain.deposit(amount);
        TransactionEntity savedTx = persistMutationsAndReturnLast(domain, entity);
        return new TransactionResult(AccountDto.from(domain), TransactionDto.fromEntity(savedTx));
    }

    public TransactionResult withdraw(String accountNumber, double amount)
            throws AccountNotFoundException, InsufficientFundsException {
        validateScale(amount, "Amount");
        AccountEntity entity = lockAndLoad(accountNumber);
        Account domain = mapper.toDomain(entity, false);
        domain.withdraw(amount);
        TransactionEntity savedTx = persistMutationsAndReturnLast(domain, entity);
        return new TransactionResult(AccountDto.from(domain), TransactionDto.fromEntity(savedTx));
    }

    public Account applyInterest(String accountNumber) throws AccountNotFoundException {
        AccountEntity entity = lockAndLoad(accountNumber);
        Account domain = mapper.toDomain(entity, false);
        if (!(domain instanceof SavingsAccount sa)) {
            throw new IllegalArgumentException("Interest applies only to savings accounts");
        }
        sa.applyInterest();
        persistMutations(domain, entity);
        return domain;
    }

    // ── Phase 10: idempotent transfer ───────────────────────────────────────

    public TransferResult transfer(String fromAcc, String toAcc, double amount, String idemKey)
            throws AccountNotFoundException, InsufficientFundsException {
        validateScale(amount, "Amount");
        if (fromAcc.equals(toAcc)) {
            throw new IllegalArgumentException("Cannot transfer to the same account");
        }

        String reqHash = IdempotencyService.sha256(fromAcc + "|" + toAcc + "|" + amount);

        if (idemKey != null && !idemKey.isBlank()) {
            Optional<String> cached = idempotency.find(idemKey, TRANSFER_ENDPOINT, reqHash);
            if (cached.isPresent()) {
                try {
                    return json.readValue(cached.get(), TransferResult.class);
                } catch (Exception e) {
                    throw new IllegalStateException("Corrupt idempotency record", e);
                }
            }
        }

        // Deterministic lock ordering (prevents deadlocks on concurrent opposite transfers)
        String first = fromAcc.compareTo(toAcc) <= 0 ? fromAcc : toAcc;
        String second = fromAcc.compareTo(toAcc) <= 0 ? toAcc : fromAcc;
        AccountEntity firstE = lockAndLoad(first);
        AccountEntity secondE = lockAndLoad(second);

        AccountEntity fromE = first.equals(fromAcc) ? firstE : secondE;
        AccountEntity toE = first.equals(fromAcc) ? secondE : firstE;

        Account fromD = mapper.toDomain(fromE, false);
        Account toD = mapper.toDomain(toE, false);

        fromD.withdraw(amount);
        toD.deposit(amount);

        // Record single TRANSFER_OUT / TRANSFER_IN ledger row per account (no duplicate WITHDRAW/DEPOSIT rows)
        Transaction outTx = new Transaction(
                fromAcc, TransactionType.TRANSFER_OUT, amount, fromD.getBalance(),
                "Transfer to " + toAcc);
        Transaction inTx = new Transaction(
                toAcc, TransactionType.TRANSFER_IN, amount, toD.getBalance(),
                "Transfer from " + fromAcc);

        fromE.setBalance(fromD.getBalance());
        toE.setBalance(toD.getBalance());
        accountRepo.save(fromE);
        accountRepo.save(toE);

        TransactionEntity outEntity = txRepo.save(mapper.toNewTransactionEntity(outTx, fromE));
        TransactionEntity inEntity = txRepo.save(mapper.toNewTransactionEntity(inTx, toE));

        TransferResult result = new TransferResult(
                AccountDto.from(fromD),
                AccountDto.from(toD),
                TransactionDto.fromEntity(outEntity),
                TransactionDto.fromEntity(inEntity)
        );

        if (idemKey != null && !idemKey.isBlank()) {
            try {
                idempotency.store(idemKey, TRANSFER_ENDPOINT, reqHash,
                        json.writeValueAsString(result));
            } catch (Exception e) {
                throw new IllegalStateException("Cannot persist idempotency record", e);
            }
        }
        return result;
    }

    // ── Phase 10: PATCH ─────────────────────────────────────────────────────

    public Account patchAccount(String accountNumber, Double newOverdraftLimit)
            throws AccountNotFoundException {
        AccountEntity entity = accountRepo.findWithDetailsByAccountNumber(accountNumber)
                .orElseThrow(() -> new AccountNotFoundException(accountNumber));
        if (newOverdraftLimit != null) {
            if (!Double.isFinite(newOverdraftLimit) || newOverdraftLimit < 0) {
                throw new IllegalArgumentException("Overdraft limit cannot be negative");
            }
            validateScale(newOverdraftLimit, "Overdraft limit");
            if (!(entity instanceof CurrentAccountEntity cae)) {
                throw new IllegalArgumentException(
                        "overdraftLimit can only be patched on CURRENT accounts");
            }
            cae.setOverdraftLimit(newOverdraftLimit);
            accountRepo.save(entity);
        }
        return mapper.toDomain(entity, false);
    }

    // ── Phase 10: DELETE ────────────────────────────────────────────────────

    public void deleteAccount(String accountNumber) throws AccountNotFoundException {
        AccountEntity entity = accountRepo.findWithDetailsByAccountNumber(accountNumber)
                .orElseThrow(() -> new AccountNotFoundException(accountNumber));
        if (Math.abs(entity.getBalance()) > 0.001) {
            throw new IllegalArgumentException(
                    "Cannot delete account " + accountNumber
                    + " — non-zero balance (" + entity.getBalance() + "). "
                    + "Withdraw all funds first.");
        }
        accountRepo.delete(entity);
    }

    // ── Phase 10: paged reads ───────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Page<AccountEntity> findAccountsPaged(String type,
                                                 String customerId,
                                                 Double minBalance,
                                                 String search,
                                                 Pageable pageable) {
        Specification<AccountEntity> spec = Specification.where(AccountSpecs.hasType(type))
                .and(AccountSpecs.hasCustomer(customerId))
                .and(AccountSpecs.minBalance(minBalance))
                .and(AccountSpecs.searchNumber(search));
        return accountRepo.findAll(spec, pageable);
    }

    @Transactional(readOnly = true)
    public Page<TransactionEntity> getStatementPage(String accountNumber, Pageable pageable)
            throws AccountNotFoundException {
        accountRepo.findById(accountNumber)
                .orElseThrow(() -> new AccountNotFoundException(accountNumber));
        return txRepo.findByAccountNumberPaged(accountNumber, pageable);
    }

    @Transactional(readOnly = true)
    public Page<TransactionEntity> getTopTransactionsPage(Pageable pageable) {
        return txRepo.findTopByAmountPaged(pageable);
    }

    /** Efficient top-N (legacy signature from Phase 9 — still used by /api/reports/top-transactions?n=) */
    @Transactional(readOnly = true)
    public List<TransactionEntity> getTopTransactions(int n) {
        if (n <= 0) {
            return List.of();
        }
        return txRepo.findTopByAmountDesc(PageRequest.of(0, n));
    }

    // ── Phase 2-style reports backed by MySQL ───────────────────────────────

    @Transactional(readOnly = true)
    public List<Account> getHighValueAccounts(double threshold) {
        return getAllAccounts().stream()
                .filter(a -> a.getBalance() >= threshold)
                .sorted(Comparator.comparingDouble(Account::getBalance).reversed())
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<AccountType, Double> getTotalBalanceByAccountType() {
        return getAllAccounts().stream()
                .collect(Collectors.groupingBy(
                        Account::getType,
                        TreeMap::new,
                        Collectors.summingDouble(Account::getBalance)));
    }

    @Transactional(readOnly = true)
    public Map<AccountType, Double> getTotalDepositsByAccountType() {
        return getAllAccounts().stream()
                .collect(Collectors.groupingBy(
                        Account::getType,
                        Collectors.flatMapping(
                                a -> a.getTransactions().stream()
                                        .filter(t -> t.getType() == TransactionType.DEPOSIT),
                                Collectors.summingDouble(Transaction::getAmount))));
    }

    @Transactional(readOnly = true)
    public List<String> getTopCustomersByBalance(int n) {
        if (n <= 0) {
            return List.of();
        }
        return getAllAccounts().stream()
                .collect(Collectors.groupingBy(
                        a -> a.getCustomer().getId() + " - " + a.getCustomer().getName(),
                        Collectors.summingDouble(Account::getBalance)))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(n)
                .map(e -> String.format("%-30s : %10.2f", e.getKey(), e.getValue()))
                .toList();
    }

    // ── helpers ─────────────────────────────────────────────────────────────

    private AccountEntity lockAndLoad(String accountNumber) throws AccountNotFoundException {
        return accountRepo.findWithLockByAccountNumber(accountNumber)
                .orElseThrow(() -> new AccountNotFoundException(accountNumber));
    }

    private UserEntity ensureUser(Customer customer) {
        return userRepo.findById(customer.getCustomerID())
                .orElseGet(() -> userRepo.saveAndFlush(mapper.toUserEntity(customer)));
    }

    private void syncAccountCounter() {
        for (String num : accountRepo.findAllAccountNumbers()) {
            Account.syncCounterFrom(num);
        }
    }

    private void persistMutations(Account domain, AccountEntity entity) {
        entity.setBalance(domain.getBalance());
        accountRepo.save(entity);
        persistTransactions(domain.getTransactions(), entity);
    }

    private TransactionEntity persistMutationsAndReturnLast(Account domain, AccountEntity entity) {
        entity.setBalance(domain.getBalance());
        accountRepo.save(entity);
        TransactionEntity last = null;
        for (Transaction t : domain.getTransactions()) {
            last = txRepo.save(mapper.toNewTransactionEntity(t, entity));
        }
        return last;
    }

    private void persistTransactions(List<Transaction> transactions, AccountEntity entity) {
        for (Transaction t : transactions) {
            if (t.getAmount() > 0) {
                txRepo.save(mapper.toNewTransactionEntity(t, entity));
            }
        }
    }

    private static void validateScale(double amount, String label) {
        if (!Double.isFinite(amount)) {
            throw new IllegalArgumentException(label + " must be a finite number");
        }
        double scaled = amount * 100.0;
        if (Math.abs(Math.rint(scaled) - scaled) > 1e-6) {
            throw new IllegalArgumentException(label + " can have at most 2 decimal places");
        }
    }
}
