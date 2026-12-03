package com.novabank.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class BankRepository {
    private final JdbcClient jdbc;

    public BankRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Account(long id, String displayName, String accountNumber, BigDecimal balance) {}
    public record Transfer(long id, long senderId, long recipientId, BigDecimal amount, Instant createdAt) {}
    public record HistoryRow(long id, String direction, String otherAccount, BigDecimal amount, Instant createdAt) {}

    public Optional<String> findPasswordHash(String email) {
        return jdbc.sql("SELECT password_hash FROM customers WHERE email = ?")
                .param(email).query(String.class).optional();
    }

    public long createCustomer(String name, String email, String passwordHash) {
        GeneratedKeyHolder key = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO customers(display_name, email, password_hash) VALUES (?, ?, ?)")
                .params(name, email, passwordHash).update(key, "id");
        return key.getKey().longValue();
    }

    public void createAccount(long customerId, String accountNumber, BigDecimal balance) {
        jdbc.sql("INSERT INTO accounts(customer_id, account_number, balance) VALUES (?, ?, ?)")
                .params(customerId, accountNumber, balance).update();
    }

    public Optional<Account> findAccount(String email) {
        return jdbc.sql("""
                SELECT a.id, c.display_name, a.account_number, a.balance
                FROM accounts a JOIN customers c ON c.id = a.customer_id
                WHERE c.email = ?
                """).param(email).query((rs, row) -> new Account(rs.getLong("id"),
                rs.getString("display_name"), rs.getString("account_number"), rs.getBigDecimal("balance"))).optional();
    }

    public boolean updateName(String email, String displayName) {
        return jdbc.sql("UPDATE customers SET display_name = ? WHERE email = ?")
                .params(displayName, email).update() == 1;
    }

    public Optional<Long> findAccountId(String number) {
        return jdbc.sql("SELECT id FROM accounts WHERE account_number = ?")
                .param(number).query(Long.class).optional();
    }

    public BigDecimal lockBalance(long accountId) {
        return jdbc.sql("SELECT balance FROM accounts WHERE id = ? FOR UPDATE")
                .param(accountId).query(BigDecimal.class).single();
    }

    public void setBalance(long accountId, BigDecimal balance) {
        jdbc.sql("UPDATE accounts SET balance = ? WHERE id = ?").params(balance, accountId).update();
    }

    public Optional<Transfer> findTransfer(long senderId, UUID requestId) {
        return jdbc.sql("""
                SELECT id, sender_id, recipient_id, amount, created_at
                FROM bank_transfers WHERE sender_id = ? AND request_id = ?
                """).params(senderId, requestId.toString()).query((rs, row) -> new Transfer(
                rs.getLong("id"), rs.getLong("sender_id"), rs.getLong("recipient_id"),
                rs.getBigDecimal("amount"), rs.getTimestamp("created_at").toInstant())).optional();
    }

    public void createTransfer(long senderId, long recipientId, BigDecimal amount, UUID requestId) {
        jdbc.sql("INSERT INTO bank_transfers(sender_id, recipient_id, amount, request_id) VALUES (?, ?, ?, ?)")
                .params(senderId, recipientId, amount, requestId.toString()).update();
    }

    public List<HistoryRow> history(long accountId, long beforeId, int limit) {
        return jdbc.sql("""
                (SELECT t.id, 'SENT' AS direction, a.account_number, t.amount, t.created_at
                 FROM bank_transfers t JOIN accounts a ON a.id = t.recipient_id
                 WHERE t.sender_id = :accountId AND t.id < :beforeId
                 ORDER BY t.id DESC LIMIT :limit)
                UNION ALL
                (SELECT t.id, 'RECEIVED' AS direction, a.account_number, t.amount, t.created_at
                 FROM bank_transfers t JOIN accounts a ON a.id = t.sender_id
                 WHERE t.recipient_id = :accountId AND t.id < :beforeId
                 ORDER BY t.id DESC LIMIT :limit)
                ORDER BY id DESC LIMIT :limit
                """).param("accountId", accountId).param("beforeId", beforeId).param("limit", limit)
                .query((rs, row) -> new HistoryRow(rs.getLong("id"), rs.getString("direction"),
                        rs.getString("account_number"), rs.getBigDecimal("amount"),
                        rs.getTimestamp("created_at").toInstant())).list();
    }

    public int healthCheck() {
        return jdbc.sql("SELECT 1").query(Integer.class).single();
    }
}
