
public class Main {

    public static void main(String[] args) {

        // Phase 3: Connect to MySQL database
        AccountRepository repository =
                new JdbcAccountRepository();

        // Create BankService using JDBC repository
        BankService service =
                new BankService(repository);

        // Start the banking application
        new BankUI(service).run();
    }
}
