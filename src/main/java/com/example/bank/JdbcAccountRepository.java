package com.example.bank;
import java.sql.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class JdbcAccountRepository implements AccountRepository {

    // Keeps one Account object per account number in this application.
    private final Map<String, Account> cache = new HashMap<>();

    public JdbcAccountRepository() {
        syncAccountCounter();
    }

    // Save an account and its transaction history.
    @Override
    public void save(Account account) {

        try (Connection conn = DatabaseConfig.getConnection()) {

            conn.setAutoCommit(false);

            try {
                upsertCustomer(conn, account.getCustomer());
                upsertAccount(conn, account);
                replaceTransactions(conn, account);

                conn.commit();

                cache.put(account.getAccountNumber(), account);

            } catch (SQLException e) {

                conn.rollback();
                throw e;
            }

        } catch (SQLException e) {

            throw new RuntimeException(
                    "save() failed for " + account.getAccountNumber(), e
            );
        }
    }

    // Find an account using its account number.
    @Override
    public Account findByNumber(String accountNumber)
            throws AccountNotFoundException {

        Account cached = cache.get(accountNumber);

        if (cached != null) {
            return cached;
        }

        String sql =
                "SELECT a.*, c.name AS c_name, c.email AS c_email " +
                "FROM account a " +
                "JOIN customer c ON c.id = a.customer_id " +
                "WHERE a.account_number = ?";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, accountNumber);

            try (ResultSet rs = ps.executeQuery()) {

                if (!rs.next()) {
                    throw new AccountNotFoundException(accountNumber);
                }

                Account account = mapRow(conn, rs);

                cache.put(account.getAccountNumber(), account);

                return account;
            }

        } catch (SQLException e) {

            throw new RuntimeException(
                    "findByNumber() failed", e
            );
        }
    }

    // Retrieve all accounts.
    @Override
    public List<Account> findAll() {

        List<Account> result = new ArrayList<>();

        String sql =
                "SELECT a.*, c.name AS c_name, c.email AS c_email " +
                "FROM account a " +
                "JOIN customer c ON c.id = a.customer_id";

        try (Connection conn = DatabaseConfig.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {

            while (rs.next()) {

                Account account = mapRow(conn, rs);

                cache.put(account.getAccountNumber(), account);

                result.add(account);
            }

        } catch (SQLException e) {

            throw new RuntimeException(
                    "findAll() failed", e
            );
        }

        return result;
    }

    // Retrieve all accounts belonging to a customer.
    @Override
    public List<Account> findByCustomer(String customerId) {

        List<Account> result = new ArrayList<>();

        String sql =
                "SELECT a.*, c.name AS c_name, c.email AS c_email " +
                "FROM account a " +
                "JOIN customer c ON c.id = a.customer_id " +
                "WHERE a.customer_id = ?";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, customerId);

            try (ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {

                    Account account = mapRow(conn, rs);

                    cache.put(account.getAccountNumber(), account);

                    result.add(account);
                }
            }

        } catch (SQLException e) {

            throw new RuntimeException(
                    "findByCustomer() failed", e
            );
        }

        return result;
    }

    // Delete an account.
    @Override
    public void delete(String accountNumber) {

        String sql =
                "DELETE FROM account WHERE account_number = ?";

        try (Connection conn = DatabaseConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, accountNumber);

            ps.executeUpdate();

            cache.remove(accountNumber);

        } catch (SQLException e) {

            throw new RuntimeException(
                    "delete() failed", e
            );
        }
    }

    // Convert a database row into a Java Account object.
    private Account mapRow(Connection conn, ResultSet rs)
            throws SQLException {

        String accountNumber =
                rs.getString("account_number");

        String customerId =
                rs.getString("customer_id");

        Customer customer = new Customer(
                customerId,
                rs.getString("c_name"),
                rs.getString("c_email")
        );

        AccountType type =
                AccountType.valueOf(rs.getString("account_type"));

        double balance =
                rs.getDouble("balance");

        double overdraft =
                rs.getObject("overdraft_limit") == null
                        ? 0.0
                        : rs.getDouble("overdraft_limit");

        List<Transaction> transactions =
                loadTransactions(conn, accountNumber);

        return Account.rehydrate(
                type,
                accountNumber,
                customer,
                balance,
                overdraft,
                transactions
        );
    }

    // Load transaction history for an account.
    private List<Transaction> loadTransactions(
            Connection conn, String accountNumber)
            throws SQLException {

        List<Transaction> list = new ArrayList<>();

        String sql =
                "SELECT tx_type, amount, balance_after, " +
                "description, created_at " +
                "FROM `transaction` " +
                "WHERE account_number = ? ORDER BY id";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, accountNumber);

            try (ResultSet rs = ps.executeQuery()) {

                while (rs.next()) {

                    list.add(new Transaction(
                            accountNumber,
                            TransactionType.valueOf(
                                    rs.getString("tx_type")
                            ),
                            rs.getDouble("amount"),
                            rs.getDouble("balance_after"),
                            rs.getString("description"),
                            rs.getTimestamp("created_at")
                                    .toLocalDateTime()
                    ));
                }
            }
        }

        return list;
    }

    // Insert or update customer details.
    private void upsertCustomer(Connection conn, Customer customer)
            throws SQLException {

        String sql =
                "INSERT INTO customer (id, name, email) " +
                "VALUES (?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE " +
                "name = VALUES(name), email = VALUES(email)";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, customer.getId());
            ps.setString(2, customer.getName());
            ps.setString(3, customer.getEmail());

            ps.executeUpdate();
        }
    }

    // Insert or update account details.
    private void upsertAccount(Connection conn, Account account)
            throws SQLException {

        double overdraft = (account instanceof CurrentAccount current)
                ? current.getOverdraftLimit()
                : 0.0;

        String sql =
                "INSERT INTO account " +
                "(account_number, customer_id, account_type, " +
                "balance, overdraft_limit) " +
                "VALUES (?, ?, ?, ?, ?) " +
                "ON DUPLICATE KEY UPDATE " +
                "customer_id = VALUES(customer_id), " +
                "account_type = VALUES(account_type), " +
                "balance = VALUES(balance), " +
                "overdraft_limit = VALUES(overdraft_limit)";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, account.getAccountNumber());
            ps.setString(2, account.getCustomer().getId());
            ps.setString(3, account.getType().name());
            ps.setDouble(4, account.getBalance());

            if (account.getType() == AccountType.CURRENT) {
                ps.setDouble(5, overdraft);
            } else {
                ps.setNull(5, Types.DECIMAL);
            }

            ps.executeUpdate();
        }
    }

    // Replace the stored transaction history with the current history.
    private void replaceTransactions(Connection conn, Account account)
            throws SQLException {

        String deleteSql =
                "DELETE FROM `transaction` WHERE account_number = ?";

        try (PreparedStatement ps = conn.prepareStatement(deleteSql)) {

            ps.setString(1, account.getAccountNumber());

            ps.executeUpdate();
        }

        String insertSql =
                "INSERT INTO `transaction` " +
                "(account_number, tx_type, amount, balance_after, " +
                "description, created_at) " +
                "VALUES (?, ?, ?, ?, ?, ?)";

        try (PreparedStatement ps = conn.prepareStatement(insertSql)) {

            for (Transaction transaction : account.getTransactions()) {

                ps.setString(1, account.getAccountNumber());
                ps.setString(2, transaction.getType().name());
                ps.setDouble(3, transaction.getAmount());
                ps.setDouble(4, transaction.getBalanceAfter());
                ps.setString(5, transaction.getDescription());

                ps.setTimestamp(
                        6,
                        Timestamp.valueOf(transaction.getTimestamp())
                );

                ps.addBatch();
            }

            ps.executeBatch();
        }
    }

    // Synchronize the account number counter with saved database accounts.
    private void syncAccountCounter() {

        String sql = "SELECT account_number FROM account";

        try (Connection conn = DatabaseConfig.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {

            while (rs.next()) {
                Account.syncCounterFrom(rs.getString(1));
            }

        } catch (SQLException e) {

            System.err.println(
                    "Warning: could not sync account counter - "
                    + e.getMessage()
            );
        }
    }
}
