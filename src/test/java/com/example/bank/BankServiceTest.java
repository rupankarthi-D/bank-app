package com.example.bank;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BankServiceTest {

    private BankService service;
    private Customer alice;
    private Customer bob;

    @BeforeEach
    void setUp() {
        service = new BankService(new InMemoryAccountRepository());
        alice = new Customer("CUST1001", "Alice Johnson", "alice@mail.com");
        bob = new Customer("CUST1002", "Bob Smith", "bob@mail.com");
    }

    @Test
    void savingsAccountRequiresMinimumInitialDeposit() {
        assertThrows(IllegalArgumentException.class,
                () -> service.openSavingsAccount(alice, 500.0));
    }

    @Test
    void savingsAccountEnforcesMinimumBalanceOnWithdraw() {
        Account savings = service.openSavingsAccount(alice, 2000.0);
        assertThrows(InsufficientFundsException.class,
                () -> service.withdraw(savings.getAccountNumber(), 1500.0));
        assertEquals(2000.0, savings.getBalance(), 0.001);
    }

    @Test
    void savingsAccountAppliesFourPercentInterest() throws Exception {
        Account savings = service.openSavingsAccount(alice, 2000.0);
        service.applyInterest(savings.getAccountNumber());
        assertEquals(2080.0, service.checkBalance(savings.getAccountNumber()), 0.001);
        assertEquals(TransactionType.INTEREST,
                service.getStatement(savings.getAccountNumber()).get(1).getType());
    }

    @Test
    void currentAccountAllowsOverdraftWithinLimitAndRejectsBeyond() throws Exception {
        Account current = service.openCurrentAccount(alice, 500.0, 1000.0);
        service.withdraw(current.getAccountNumber(), 1200.0);
        assertEquals(-700.0, service.checkBalance(current.getAccountNumber()), 0.001);

        assertThrows(InsufficientFundsException.class,
                () -> service.withdraw(current.getAccountNumber(), 400.0));
    }

    @Test
    void currentAccountRejectsNegativeInitialDepositOrOverdraft() {
        assertThrows(IllegalArgumentException.class,
                () -> service.openCurrentAccount(alice, -10.0, 500.0));
        assertThrows(IllegalArgumentException.class,
                () -> service.openCurrentAccount(alice, 100.0, -50.0));
    }

    @Test
    void applyInterestRejectsCurrentAccount() {
        Account current = service.openCurrentAccount(alice, 1000.0, 500.0);
        assertThrows(IllegalArgumentException.class,
                () -> service.applyInterest(current.getAccountNumber()));
    }

    @Test
    void transferMovesFundsAndRecordsBothSides() throws Exception {
        Account from = service.openSavingsAccount(alice, 5000.0);
        Account to = service.openCurrentAccount(bob, 1000.0, 500.0);

        service.transfer(from.getAccountNumber(), to.getAccountNumber(), 1500.0);

        assertEquals(3500.0, service.checkBalance(from.getAccountNumber()), 0.001);
        assertEquals(2500.0, service.checkBalance(to.getAccountNumber()), 0.001);

        List<Transaction> fromTx = service.getStatement(from.getAccountNumber());
        List<Transaction> toTx = service.getStatement(to.getAccountNumber());
        assertEquals(TransactionType.TRANSFER_OUT, fromTx.get(fromTx.size() - 1).getType());
        assertEquals(TransactionType.TRANSFER_IN, toTx.get(toTx.size() - 1).getType());
    }

    @Test
    void transferRejectsSameAccount() {
        Account a = service.openSavingsAccount(alice, 2000.0);
        assertThrows(IllegalArgumentException.class,
                () -> service.transfer(a.getAccountNumber(), a.getAccountNumber(), 100.0));
    }

    @Test
    void unknownAccountThrowsNotFound() {
        assertThrows(AccountNotFoundException.class, () -> service.getAccount("NOPE9999"));
        assertThrows(AccountNotFoundException.class, () -> service.deposit("NOPE9999", 100.0));
    }

    @Test
    void reportingAggregationsWorkAsExpected() throws Exception {
        Account s = service.openSavingsAccount(alice, 5000.0);
        service.deposit(s.getAccountNumber(), 1000.0);
        service.openCurrentAccount(bob, 2000.0, 500.0);

        List<Account> highValue = service.getHighValueAccounts(3000.0);
        assertEquals(1, highValue.size());
        assertEquals(s.getAccountNumber(), highValue.get(0).getAccountNumber());

        Map<AccountType, Double> totals = service.getTotalBalanceByAccountType();
        assertEquals(6000.0, totals.get(AccountType.SAVINGS), 0.001);
        assertEquals(2000.0, totals.get(AccountType.CURRENT), 0.001);

        assertEquals(2, service.getTopTransactions(2).size());
        assertEquals(2, service.getTopCustomersByBalance(5).size());
    }
}
