package com.novabank.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.novabank.repository.BankRepository;
import com.novabank.repository.BankRepository.Account;
import com.novabank.repository.BankRepository.HistoryRow;
import com.novabank.repository.BankRepository.Transfer;

@Service
public class BankService {
    private static final BigDecimal OPENING_BALANCE = new BigDecimal("10000.00");
    private static final BigDecimal MAX_BALANCE = new BigDecimal("9999999999999.99");
    private static final int PAGE_SIZE = 20;

    private final BankRepository repository;
    private final PasswordEncoder passwords;

    public BankService(BankRepository repository, PasswordEncoder passwords) {
        this.repository = repository;
        this.passwords = passwords;
    }

    public record AccountView(String displayName, String accountNumber, String balance) {}
    public record Receipt(String id, String recipientAccount, String amount, Instant createdAt) {}
    public record HistoryItem(String id, String direction, String otherAccount, String amount, Instant createdAt) {}
    public record HistoryPage(List<HistoryItem> items, String nextBeforeId) {}

    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public void register(String displayName, String email, String password) {
        long customerId;
        try {
            customerId = repository.createCustomer(displayName.strip(), normalizeEmail(email), passwords.encode(password));
        } catch (DuplicateKeyException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already uses that email.");
        }
        String accountNumber = String.format(Locale.ROOT, "%012d", customerId);
        repository.createAccount(customerId, accountNumber, OPENING_BALANCE);
    }

    public AccountView account(String email) {
        Account account = requireAccount(email);
        return new AccountView(account.displayName(), account.accountNumber(), account.balance().toPlainString());
    }

    @Transactional
    public AccountView rename(String email, String displayName) {
        if (!repository.updateName(email, displayName.strip())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Account unavailable.");
        }
        return account(email);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Receipt transfer(String email, String recipientNumber, BigDecimal requestedAmount, UUID requestId) {
        long senderId = requireAccount(email).id();
        long recipientId = repository.findAccountId(recipientNumber).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipient account was not found."));
        if (senderId == recipientId) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a different recipient account.");
        }

        // Every transfer locks the lower account ID first, even when money moves in the opposite direction.
        long firstId = Math.min(senderId, recipientId);
        long secondId = Math.max(senderId, recipientId);
        BigDecimal firstBalance = repository.lockBalance(firstId);
        BigDecimal secondBalance = repository.lockBalance(secondId);

        BigDecimal amount = requestedAmount.setScale(2);
        var previous = repository.findTransfer(senderId, requestId);
        if (previous.isPresent()) {
            Transfer existing = previous.get();
            if (existing.recipientId() != recipientId || existing.amount().compareTo(amount) != 0) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "That request ID belongs to another transfer.");
            }
            return receipt(existing, recipientNumber);
        }

        BigDecimal senderBalance = senderId == firstId ? firstBalance : secondBalance;
        BigDecimal recipientBalance = recipientId == firstId ? firstBalance : secondBalance;
        if (senderBalance.compareTo(amount) < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient demo balance.");
        }
        if (recipientBalance.add(amount).compareTo(MAX_BALANCE) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Recipient balance limit exceeded.");
        }

        repository.setBalance(senderId, senderBalance.subtract(amount));
        repository.setBalance(recipientId, recipientBalance.add(amount));
        repository.createTransfer(senderId, recipientId, amount, requestId);
        return receipt(repository.findTransfer(senderId, requestId).orElseThrow(), recipientNumber);
    }

    public HistoryPage history(String email, long beforeId) {
        List<HistoryRow> rows = repository.history(requireAccount(email).id(), beforeId, PAGE_SIZE + 1);
        List<HistoryItem> items = rows.stream().limit(PAGE_SIZE).map(row -> new HistoryItem(
                Long.toString(row.id()), row.direction(), row.otherAccount(),
                row.amount().toPlainString(), row.createdAt())).toList();
        String next = rows.size() > PAGE_SIZE ? items.getLast().id() : null;
        return new HistoryPage(items, next);
    }

    private Receipt receipt(Transfer transfer, String recipientNumber) {
        return new Receipt(Long.toString(transfer.id()), recipientNumber,
                transfer.amount().toPlainString(), transfer.createdAt());
    }

    private Account requireAccount(String email) {
        return repository.findAccount(email).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Account unavailable."));
    }
}
