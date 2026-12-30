package com.example.bank;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public abstract class Account {

    private static int counter = 1000;

    private final String accountNumber;
    protected double balance;
    private final Customer customer;
    private final List<Transaction> transactions = new ArrayList<>();

    // Normal constructor - creates a new account
    protected Account(Customer customer, double initialDeposit) {

        this.accountNumber = "ACC" + (++counter);
        this.customer = customer;
        this.balance = initialDeposit;

        addTransaction(
                TransactionType.DEPOSIT,
                initialDeposit,
                "Initial deposit"
        );
    }

    // Phase 3 constructor - restores an existing account from MySQL
    protected Account(
            String accountNumber,
            Customer customer,
            double balance,
            boolean rehydrating
    ) {

        this.accountNumber = accountNumber;
        this.customer = customer;
        this.balance = balance;
    }

    // Returns the account type
    public abstract AccountType getType();

    // Deposit money
    public void deposit(double amount) {

        validateAmount(amount);

        balance += amount;

        addTransaction(
                TransactionType.DEPOSIT,
                amount,
                "Deposit"
        );
    }

    // Withdraw money
    public abstract void withdraw(double amount)
            throws InsufficientFundsException;

    // Add a transaction to account history
    protected void addTransaction(
            TransactionType type,
            double amount,
            String description
    ) {

        transactions.add(
                new Transaction(
                        accountNumber,
                        type,
                        amount,
                        balance,
                        description
                )
        );
    }

    // Reclassify the most recent transaction (e.g., WITHDRAW/DEPOSIT -> TRANSFER_OUT/TRANSFER_IN)
    void retypeLastTransaction(TransactionType type, String description) {
        int last = transactions.size() - 1;
        Transaction prev = transactions.get(last);
        transactions.set(last, new Transaction(
                prev.getAccountNumber(),
                type,
                prev.getAmount(),
                prev.getBalanceAfter(),
                description,
                prev.getTimestamp()
        ));
    }

    // Validate transaction amount
    protected void validateAmount(double amount) {

        if (amount <= 0) {
            throw new IllegalArgumentException(
                    "Amount must be positive"
            );
        }
    }

    // Phase 3 - restore account and transaction history
    public static Account rehydrate(
            AccountType type,
            String accountNumber,
            Customer customer,
            double balance,
            double extra,
            List<Transaction> transactions
    ) {

        Account account;

        switch (type) {

            case SAVINGS:
                account = new SavingsAccount(
                        accountNumber,
                        customer,
                        balance
                );
                break;

            case CURRENT:
                account = new CurrentAccount(
                        accountNumber,
                        customer,
                        balance,
                        extra
                );
                break;

            default:
                throw new IllegalArgumentException(
                        "Unknown account type: " + type
                );
        }

        account.transactions.addAll(transactions);

        syncCounterFrom(accountNumber);

        return account;
    }

    // Phase 3 - synchronize account number counter
    public static void syncCounterFrom(String accountNumber) {

        try {

            if (accountNumber != null
                    && accountNumber.startsWith("ACC")) {

                int number = Integer.parseInt(
                        accountNumber.substring(3)
                );

                if (number > counter) {
                    counter = number;
                }
            }

        } catch (NumberFormatException e) {

            throw new IllegalArgumentException(
                    "Invalid account number: " + accountNumber,
                    e
            );
        }
    }

    // Get account number
    public String getAccountNumber() {
        return accountNumber;
    }

    // Get balance
    public double getBalance() {
        return balance;
    }

    // Get customer
    public Customer getCustomer() {
        return customer;
    }

    // Get transaction history
    public List<Transaction> getTransactions() {
        return Collections.unmodifiableList(transactions);
    }

    @Override
    public String toString() {

        return String.format(
                "%-10s | %-15s | Owner: %-20s | Balance: %10.2f",
                accountNumber,
                getClass().getSimpleName(),
                customer.getName(),
                balance
        );
    }
}
