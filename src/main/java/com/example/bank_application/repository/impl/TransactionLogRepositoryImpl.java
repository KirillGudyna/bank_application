package com.example.bank_application.repository.impl;

import com.example.bank_application.domain.Transaction;
import com.example.bank_application.repository.TransactionLogRepository;
import com.example.bank_application.storage.TransactionLogs;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

@Repository
@RequiredArgsConstructor
public class TransactionLogRepositoryImpl implements TransactionLogRepository {

    private final TransactionLogs transactionLogs;

    private final AtomicLong idGenerator = new AtomicLong(0);

    @Override
    public Transaction save(Transaction transaction) {
        if (transaction.getId() == null) {
            transaction.setId(idGenerator.incrementAndGet());
        } else {
            idGenerator.accumulateAndGet(
                    transaction.getId(),
                    Math::max
            );
        }

        return transactionLogs.add(transaction);
    }

    @Override
    public Optional<Transaction> findById(Long id) {
        return transactionLogs.findById(id);
    }

    @Override
    public List<Transaction> findAll() {
        return transactionLogs.findAll();
    }

    @Override
    public List<Transaction> findByAccountId(Long accountId) {
        return transactionLogs.findAll()
                .stream()
                .filter(transaction ->
                        Objects.equals(
                                accountId,
                                transaction.getSourceAccountId()
                        )
                                || Objects.equals(
                                accountId,
                                transaction.getTargetAccountId()
                        )
                )
                .toList();
    }

    @Override
    public boolean existsByRollbackOfTransactionId(Long transactionId) {
        return transactionLogs.findAll().stream()
                .anyMatch(transaction ->
                        transaction.getRollbackOfTransactionId() != null
                                && transaction.getRollbackOfTransactionId()
                                .equals(transactionId)
                );
    }

    @Override
    public ReentrantLock lockFor(Long transactionId) {
        return transactionLogs.lockFor(transactionId);
    }
}
