package com.example.bank_application.storage;

import com.example.bank_application.domain.Transaction;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.locks.ReentrantLock;

@Component
public class TransactionLogs {

    private final ConcurrentLinkedDeque<Transaction> transactions =
            new ConcurrentLinkedDeque<>();

    private final ConcurrentHashMap<Long, Transaction> transactionIndex =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Long, ReentrantLock> transactionLocks =
            new ConcurrentHashMap<>();

    public Transaction add(Transaction transaction) {
        transactionIndex.put(transaction.getId(), transaction);
        transactions.addFirst(transaction);
        return transaction;
    }

    public Optional<Transaction> findById(Long id) {
        return Optional.ofNullable(transactionIndex.get(id));
    }

    public List<Transaction> findAll() {
        return List.copyOf(transactions);
    }

    public List<Transaction> findByAccountId(Long accountId) {
        return transactions.stream()
                .filter(transaction ->
                        accountId.equals(transaction.getSourceAccountId())
                                || accountId.equals(transaction.getTargetAccountId())
                )
                .toList();
    }

    public ReentrantLock lockFor(Long transactionId) {
        return transactionLocks.computeIfAbsent(
                transactionId,
                ignored -> new ReentrantLock()
        );
    }
}
