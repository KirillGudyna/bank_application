package com.example.bank_application.repository;

import com.example.bank_application.domain.Transaction;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

public interface TransactionLogRepository {

    Transaction save(Transaction transaction);

    Optional<Transaction> findById(Long id);

    List<Transaction> findAll();

    List<Transaction> findByAccountId(Long accountId);

    boolean existsByRollbackOfTransactionId(Long transactionId);

    ReentrantLock lockFor(Long transactionId);
}
