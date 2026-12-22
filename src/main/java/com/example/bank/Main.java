package com.example.bank;

public class Main {

    public static void main(String[] args) {

        // Connect to MySQL database
        AccountRepository repository = new JdbcAccountRepository();

        // Create BankService
        BankService service = new BankService(repository);

        // Start banking application
        new BankUI(service).run();
    }
}
