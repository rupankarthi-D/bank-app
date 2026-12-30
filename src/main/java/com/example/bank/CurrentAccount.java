package com.example.bank;
public class CurrentAccount extends Account {

    private final double overdraftLimit;

    // Creates a new current account
    public CurrentAccount(Customer customer,
                          double initialDeposit,
                          double overdraftLimit) {

        super(customer, requireValidInitialDeposit(initialDeposit, overdraftLimit));
        this.overdraftLimit = overdraftLimit;
    }

    private static double requireValidInitialDeposit(double initialDeposit,
                                                     double overdraftLimit) {
        if (initialDeposit < 0) {
            throw new IllegalArgumentException(
                    "Initial deposit cannot be negative"
            );
        }
        if (overdraftLimit < 0) {
            throw new IllegalArgumentException(
                    "Overdraft limit cannot be negative"
            );
        }
        return initialDeposit;
    }

    // Restores an existing current account from the database
    protected CurrentAccount(String accountNumber,
                             Customer customer,
                             double balance,
                             double overdraftLimit) {

        super(accountNumber, customer, balance, true);
        this.overdraftLimit = overdraftLimit;
    }

    @Override
    public AccountType getType() {
        return AccountType.CURRENT;
    }

    // Returns the overdraft limit for database storage
    public double getOverdraftLimit() {
        return overdraftLimit;
    }

    @Override
    public void withdraw(double amount)
            throws InsufficientFundsException {

        validateAmount(amount);

        if (balance - amount < -overdraftLimit) {
            throw new InsufficientFundsException(
                    "Overdraft limit of "
                            + overdraftLimit
                            + " exceeded"
            );
        }

        balance -= amount;

        addTransaction(
                TransactionType.WITHDRAW,
                amount,
                "Withdrawal (overdraft allowed)"
        );
    }
}
