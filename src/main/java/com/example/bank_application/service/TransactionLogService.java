package com.example.bank_application.service;


import com.example.bank_application.domain.Account;
import com.example.bank_application.domain.Transaction;
import com.example.bank_application.domain.TransactionType;
import com.example.bank_application.domain.dto.TransactionDto;
import com.example.bank_application.exception.InsufficientFundsException;
import com.example.bank_application.exception.ObjectNotFoundException;
import com.example.bank_application.factory.TransactionFactory;
import com.example.bank_application.repository.AccountRepository;
import com.example.bank_application.repository.TransactionLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

@Service
@RequiredArgsConstructor
public class TransactionLogService {

    private final AccountRepository accountRepository;
    private final TransactionLogRepository transactionLogRepository;
    private final TransactionFactory transactionFactory;

    public TransactionDto deposit(TransactionDto dto) {
        validateTransactionDto(dto);
        validateAccountId(dto.sourceAccountId());
        validateAmount(dto.amount());

        Long accountId = dto.sourceAccountId();

        ReentrantLock lock = accountRepository.lockFor(accountId);
        lock.lock();

        try {
            Account account = getAccountEntityById(accountId);

            account.setBalance(
                    account.getBalance().add(dto.amount())
            );

            accountRepository.save(account);

            Transaction transaction = Transaction.builder()
                    .sourceAccountId(null)
                    .targetAccountId(accountId)
                    .amount(dto.amount())
                    .type(TransactionType.DEPOSIT)
                    .createdAt(Instant.now())
                    .build();

            Transaction savedTransaction =
                    transactionLogRepository.save(transaction);

            return transactionFactory.toDto(savedTransaction);

        } finally {
            lock.unlock();
        }
    }

    public TransactionDto withdraw(TransactionDto dto) {
        validateTransactionDto(dto);
        validateAccountId(dto.sourceAccountId());
        validateAmount(dto.amount());

        Long accountId = dto.sourceAccountId();

        ReentrantLock lock = accountRepository.lockFor(accountId);
        lock.lock();

        try {
            Account account = getAccountEntityById(accountId);

            if (account.getBalance().compareTo(dto.amount()) < 0) {
                throw new InsufficientFundsException();
            }

            account.setBalance(
                    account.getBalance().subtract(dto.amount())
            );

            accountRepository.save(account);

            Transaction transaction = Transaction.builder()
                    .sourceAccountId(accountId)
                    .targetAccountId(null)
                    .amount(dto.amount())
                    .type(TransactionType.WITHDRAWAL)
                    .createdAt(Instant.now())
                    .build();

            Transaction savedTransaction =
                    transactionLogRepository.save(transaction);

            return transactionFactory.toDto(savedTransaction);

        } finally {
            lock.unlock();
        }
    }

    public TransactionDto transfer(TransactionDto dto) {
        validateTransactionDto(dto);
        validateAmount(dto.amount());

        Long sourceAccountId = dto.sourceAccountId();
        Long targetAccountId = dto.targetAccountId();

        if (sourceAccountId == null || targetAccountId == null) {
            throw new IllegalArgumentException(
                    "Account IDs must not be null"
            );
        }

        if (sourceAccountId.equals(targetAccountId)) {
            throw new IllegalArgumentException(
                    "Cannot transfer money to the same account"
            );
        }

        Long firstAccountId = Math.min(sourceAccountId, targetAccountId);
        Long secondAccountId = Math.max(sourceAccountId, targetAccountId);

        ReentrantLock firstLock =
                accountRepository.lockFor(firstAccountId);

        ReentrantLock secondLock =
                accountRepository.lockFor(secondAccountId);

        firstLock.lock();
        secondLock.lock();

        try {
            Account sourceAccount =
                    getAccountEntityById(sourceAccountId);

            Account targetAccount =
                    getAccountEntityById(targetAccountId);

            if (sourceAccount.getBalance().compareTo(dto.amount()) < 0) {
                throw new InsufficientFundsException();
            }

            sourceAccount.setBalance(
                    sourceAccount.getBalance().subtract(dto.amount())
            );

            targetAccount.setBalance(
                    targetAccount.getBalance().add(dto.amount())
            );

            accountRepository.save(sourceAccount);
            accountRepository.save(targetAccount);

            Transaction transaction = Transaction.builder()
                    .sourceAccountId(sourceAccountId)
                    .targetAccountId(targetAccountId)
                    .amount(dto.amount())
                    .type(TransactionType.TRANSFER)
                    .createdAt(Instant.now())
                    .build();

            Transaction savedTransaction =
                    transactionLogRepository.save(transaction);

            return transactionFactory.toDto(savedTransaction);

        } finally {
            secondLock.unlock();
            firstLock.unlock();
        }
    }

    public TransactionDto rollback(Long transactionId) {
        if (transactionId == null) {
            throw new IllegalArgumentException(
                    "Transaction ID must not be null"
            );
        }

        ReentrantLock transactionLock =
                transactionLogRepository.lockFor(transactionId);

        transactionLock.lock();

        try {
            Transaction original = transactionLogRepository
                    .findById(transactionId)
                    .orElseThrow(() ->
                            new ObjectNotFoundException(
                                    "Transaction",
                                    transactionId
                            )
                    );

            if (original.getType() == TransactionType.ROLLBACK) {
                throw new IllegalArgumentException(
                        "Cannot rollback a rollback transaction"
                );
            }

            if (transactionLogRepository
                    .existsByRollbackOfTransactionId(transactionId)) {
                throw new IllegalArgumentException(
                        "Transaction has already been rolled back: "
                                + transactionId
                );
            }

            Long sourceId = original.getSourceAccountId();
            Long targetId = original.getTargetAccountId();

            List<Long> accountIds = new ArrayList<>();

            if (sourceId != null) {
                accountIds.add(sourceId);
            }

            if (targetId != null) {
                accountIds.add(targetId);
            }

            accountIds.sort(Long::compareTo);

            List<ReentrantLock> accountLocks = accountIds.stream()
                    .map(accountRepository::lockFor)
                    .toList();

            accountLocks.forEach(ReentrantLock::lock);

            try {
                Account sourceAccount = sourceId == null
                        ? null
                        : getAccountEntityById(sourceId);

                Account targetAccount = targetId == null
                        ? null
                        : getAccountEntityById(targetId);

                switch (original.getType()) {
                    case DEPOSIT -> {
                        if (targetAccount.getBalance()
                                .compareTo(original.getAmount()) < 0) {
                            throw new InsufficientFundsException();
                        }

                        targetAccount.setBalance(
                                targetAccount.getBalance()
                                        .subtract(original.getAmount())
                        );
                    }

                    case WITHDRAWAL -> sourceAccount.setBalance(
                            sourceAccount.getBalance()
                                    .add(original.getAmount())
                    );

                    case TRANSFER -> {
                        if (targetAccount.getBalance()
                                .compareTo(original.getAmount()) < 0) {
                            throw new InsufficientFundsException();
                        }

                        sourceAccount.setBalance(
                                sourceAccount.getBalance()
                                        .add(original.getAmount())
                        );

                        targetAccount.setBalance(
                                targetAccount.getBalance()
                                        .subtract(original.getAmount())
                        );
                    }

                    default -> throw new IllegalArgumentException(
                            "Unsupported transaction type"
                    );
                }

                if (sourceAccount != null) {
                    accountRepository.save(sourceAccount);
                }

                if (targetAccount != null) {
                    accountRepository.save(targetAccount);
                }

                Transaction rollback = Transaction.builder()
                        .sourceAccountId(sourceId)
                        .targetAccountId(targetId)
                        .amount(original.getAmount())
                        .type(TransactionType.ROLLBACK)
                        .rollbackOfTransactionId(transactionId)
                        .createdAt(Instant.now())
                        .build();

                Transaction savedRollback =
                        transactionLogRepository.save(rollback);

                return transactionFactory.toDto(savedRollback);

            } finally {
                for (int i = accountLocks.size() - 1; i >= 0; i--) {
                    accountLocks.get(i).unlock();
                }
            }

        } finally {
            transactionLock.unlock();
        }
    }

    private Account getAccountEntityById(Long id) {
        return accountRepository.findById(id)
                .orElseThrow(() ->
                        new ObjectNotFoundException("Account", id)
                );
    }

    private void validateTransactionDto(TransactionDto dto) {
        if (dto == null) {
            throw new IllegalArgumentException(
                    "Transaction data must not be null"
            );
        }
    }

    private void validateAccountId(Long accountId) {
        if (accountId == null) {
            throw new IllegalArgumentException(
                    "Account ID must not be null"
            );
        }
    }

    private void validateAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Transaction amount must be greater than zero"
            );
        }
    }
}