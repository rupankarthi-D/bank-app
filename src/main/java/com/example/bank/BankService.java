package com.example.bank;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Collectors;

public class BankService {
    private final AccountRepository repository;

    public BankService(AccountRepository repository) {
        this.repository = repository;
    }

    // =========================================================================
    // Phase 1 — Core operations
    // =========================================================================

    public Account openSavingsAccount(Customer customer, double initialDeposit) {
        Account a = new SavingsAccount(customer, initialDeposit);
        repository.save(a);
        return a;
    }

    public Account openCurrentAccount(Customer customer,
                                      double initialDeposit,
                                      double overdraftLimit) {
        Account a = new CurrentAccount(customer, initialDeposit, overdraftLimit);
        repository.save(a);
        return a;
    }

    public void deposit(String accountNumber, double amount)
            throws AccountNotFoundException {
        Account account = repository.findByNumber(accountNumber);
        account.deposit(amount);
        repository.save(account);
    }

    public void withdraw(String accountNumber, double amount)
            throws AccountNotFoundException, InsufficientFundsException {
        Account account = repository.findByNumber(accountNumber);
        account.withdraw(amount);
        repository.save(account);
    }

    public void transfer(String fromAcc, String toAcc, double amount)
            throws AccountNotFoundException, InsufficientFundsException {
        if (fromAcc.equals(toAcc)) {
            throw new IllegalArgumentException(
                    "Source and destination accounts must be different"
            );
        }

        Account from = repository.findByNumber(fromAcc);
        Account to   = repository.findByNumber(toAcc);

        from.withdraw(amount);
        from.retypeLastTransaction(TransactionType.TRANSFER_OUT,
                "Transfer to " + toAcc);

        to.deposit(amount);
        to.retypeLastTransaction(TransactionType.TRANSFER_IN,
                "Transfer from " + fromAcc);

        repository.saveAll(List.of(from, to));
    }

    public double checkBalance(String accountNumber) throws AccountNotFoundException {
        return repository.findByNumber(accountNumber).getBalance();
    }

    public Account getAccount(String accountNumber) throws AccountNotFoundException {
        return repository.findByNumber(accountNumber);
    }

    public List<Transaction> getStatement(String accountNumber)
            throws AccountNotFoundException {
        return repository.findByNumber(accountNumber).getTransactions();
    }

    public List<Account> getAllAccounts() {
        return repository.findAll();
    }

    public List<Account> getAccountsByCustomer(String customerId) {
        return repository.findByCustomer(customerId);
    }

    public void applyInterest(String accountNumber) throws AccountNotFoundException {
        Account a = repository.findByNumber(accountNumber);
        if (a instanceof SavingsAccount sa) {
            sa.applyInterest();
            repository.save(sa);
        } else {
            throw new IllegalArgumentException("Interest applies only to savings accounts");
        }
    }

    // =========================================================================
    // Phase 2 — Reporting (Streams & Collectors)
    // =========================================================================

    /** 1a. Accounts at or above a balance threshold, richest first. */
    public List<Account> getHighValueAccounts(double threshold) {
        return repository.findAll().stream()
                .filter(a -> a.getBalance() >= threshold)
                .sorted(Comparator.comparingDouble(Account::getBalance).reversed())
                .toList();
    }

    /** 1b. Total balance grouped by account type (sorted by enum order). */
    public Map<AccountType, Double> getTotalBalanceByAccountType() {
        return repository.findAll().stream()
                .collect(Collectors.groupingBy(
                        Account::getType,
                        TreeMap::new,
                        Collectors.summingDouble(Account::getBalance)));
    }

    /** 1c. Total of DEPOSIT transactions grouped by account type. */
    public Map<AccountType, Double> getTotalDepositsByAccountType() {
        return repository.findAll().stream()
                .collect(Collectors.groupingBy(
                        Account::getType,
                        Collectors.flatMapping(
                                a -> a.getTransactions().stream()
                                        .filter(t -> t.getType() == TransactionType.DEPOSIT),
                                Collectors.summingDouble(Transaction::getAmount))));
    }

    /** 2. Top N largest transactions across all accounts, richest first. */
    public List<Transaction> getTopTransactions(int n) {
        return repository.findAll().stream()
                .flatMap(a -> a.getTransactions().stream())
                .sorted(Comparator.comparingDouble(Transaction::getAmount).reversed())
                .limit(n)
                .toList();
    }

    /** 3. Richest account wrapped in Optional. */
    public Optional<Account> getRichestAccount() {
        return repository.findAll().stream()
                .max(Comparator.comparingDouble(Account::getBalance));
    }

    /** 4. Accounts grouped by type. */
    public Map<AccountType, List<Account>> groupAccountsByType() {
        return repository.findAll().stream()
                .collect(Collectors.groupingBy(Account::getType));
    }

    /** 5. All accounts sorted by balance descending. */
    public List<Account> getAccountsSortedByBalance() {
        return repository.findAll().stream()
                .sorted(Comparator.comparingDouble(Account::getBalance).reversed())
                .toList();
    }

    /** 6. Total balance per customer (key = "id - name"). */
    public Map<String, Double> getCustomerTotalBalance() {
        return repository.findAll().stream()
                .collect(Collectors.groupingBy(
                        a -> a.getCustomer().getId() + " - " + a.getCustomer().getName(),
                        Collectors.summingDouble(Account::getBalance)));
    }

    /** 7. Top N customers by total balance, pre-formatted. */
    public List<String> getTopCustomersByBalance(int n) {
        return getCustomerTotalBalance().entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(n)
                .map(e -> String.format("%-30s : %10.2f", e.getKey(), e.getValue()))
                .toList();
    }
}
