package com.example.bank_application.service;


import com.example.bank_application.domain.Account;
import com.example.bank_application.domain.Transaction;
import com.example.bank_application.domain.TransactionType;
import com.example.bank_application.domain.dto.TransactionDto;
import com.example.bank_application.factory.TransactionFactory;
import com.example.bank_application.repository.AccountRepository;
import com.example.bank_application.repository.TransactionLogRepository;
import com.example.bank_application.repository.impl.AccountRepositoryImpl;
import com.example.bank_application.repository.impl.TransactionLogRepositoryImpl;
import com.example.bank_application.storage.AccountsStorage;
import com.example.bank_application.storage.TransactionLogs;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TransactionLogServiceConcurrencyTest {

    private static final int THREAD_COUNT = 10;

    private AccountRepository accountRepository;
    private TransactionLogRepository transactionLogRepository;
    private TransactionLogService transactionLogService;

    private Long accountId;

    @BeforeEach
    void setUp() {
        // Отдельное хранилище для теста.
        // Основное хранилище приложения не затрагивается.
        AccountsStorage accountsStorage = new AccountsStorage();
        TransactionLogs transactionLogs = new TransactionLogs();

        accountRepository = new AccountRepositoryImpl(accountsStorage);
        transactionLogRepository =
                new TransactionLogRepositoryImpl(transactionLogs);

        TransactionFactory transactionFactory = new TransactionFactory();

        transactionLogService = new TransactionLogService(
                accountRepository,
                transactionLogRepository,
                transactionFactory
        );

        Account account = new Account(
                "Concurrency Test",
                new BigDecimal("1000.00"),
                Instant.now()
        );

        accountRepository.save(account);
        accountId = account.getId();

        assertNotNull(accountId, "Account ID must be generated");

        System.out.println("\n========== INITIAL STATE ==========");
        printBalance(0, "INITIAL BALANCE");
    }

    @Test
    void concurrentTransactions_onSingleAccountTest() throws Exception {

        ExecutorService executor =
                Executors.newFixedThreadPool(THREAD_COUNT);

        CountDownLatch ready = new CountDownLatch(THREAD_COUNT);
        CountDownLatch start = new CountDownLatch(1);

        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < THREAD_COUNT; i++) {

                final int threadNumber = i + 1;

                Future<?> future = executor.submit(() -> {

                    ready.countDown();

                    // Все потоки ждут общего старта.
                    start.await();

                    System.out.printf(
                            "[Thread-%02d] STARTED%n",
                            threadNumber
                    );

                    // 1. Пополнение +10.
                    transactionLogService.deposit(
                            createDto("10.00")
                    );

                    printBalance(
                            threadNumber,
                            "DEPOSIT +10.00"
                    );

                    randomPause();

                    // 2. Снятие -5.
                    TransactionDto withdrawal =
                            transactionLogService.withdraw(
                                    createDto("5.00")
                            );

                    printBalance(
                            threadNumber,
                            "WITHDRAW -5.00"
                    );

                    randomPause();

                    // 3. Отмена собственного снятия.
                    TransactionDto rollback =
                            transactionLogService.rollback(
                                    withdrawal.id()
                            );

                    printBalance(
                            threadNumber,
                            "ROLLBACK ID=" + rollback.id()
                    );

                    randomPause();

                    // 4. Финальное пополнение +3.
                    transactionLogService.deposit(
                            createDto("3.00")
                    );

                    printBalance(
                            threadNumber,
                            "DEPOSIT +3.00"
                    );

                    System.out.printf(
                            "[Thread-%02d] FINISHED%n",
                            threadNumber
                    );

                    return null;
                });

                futures.add(future);
            }

            assertTrue(
                    ready.await(5, TimeUnit.SECONDS),
                    "Not all threads became ready"
            );

            System.out.println(
                    "\n========== STARTING CONCURRENT OPERATIONS =========="
            );

            start.countDown();

            for (Future<?> future : futures) {
                future.get(30, TimeUnit.SECONDS);
            }

        } finally {
            start.countDown();

            executor.shutdown();

            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();

                assertTrue(
                        executor.awaitTermination(5, TimeUnit.SECONDS),
                        "Executor did not terminate"
                );
            }
        }

        verifyFinalState();
    }

    private void verifyFinalState() {

        Account account = accountRepository
                .findById(accountId)
                .orElseThrow();

        List<Transaction> transactions =
                transactionLogRepository.findAll();

        long depositCount = transactions.stream()
                .filter(t -> t.getType() == TransactionType.DEPOSIT)
                .count();

        long withdrawalCount = transactions.stream()
                .filter(t -> t.getType() == TransactionType.WITHDRAWAL)
                .count();

        long rollbackCount = transactions.stream()
                .filter(t -> t.getType() == TransactionType.ROLLBACK)
                .count();

        System.out.println("\n========== FINAL STATE ==========");
        printBalance(0, "FINAL BALANCE");

        System.out.println("\n========== TRANSACTION SUMMARY ==========");
        System.out.println("Total transactions: " + transactions.size());
        System.out.println("DEPOSIT: " + depositCount);
        System.out.println("WITHDRAWAL: " + withdrawalCount);
        System.out.println("ROLLBACK: " + rollbackCount);

        // 1000 + 10 * (10 - 5 + 5 + 3) = 1130
        assertEquals(
                new BigDecimal("1130.00"),
                account.getBalance(),
                "Unexpected final account balance"
        );

        assertEquals(40, transactions.size());
        assertEquals(20, depositCount);
        assertEquals(10, withdrawalCount);
        assertEquals(10, rollbackCount);

        // Проверяем, что каждый rollback ссылается
        // на исходную withdrawal-транзакцию.
        List<Transaction> rollbacks = transactions.stream()
                .filter(t -> t.getType() == TransactionType.ROLLBACK)
                .toList();

        for (Transaction rollback : rollbacks) {

            assertNotNull(rollback.getRollbackOfTransactionId());

            Transaction original = transactionLogRepository
                    .findById(rollback.getRollbackOfTransactionId())
                    .orElseThrow();

            assertEquals(
                    TransactionType.WITHDRAWAL,
                    original.getType(),
                    "Rollback must reference a withdrawal"
            );
        }

        System.out.println("\n========== ALL ASSERTIONS PASSED ==========");
    }

    private void printBalance(int threadNumber, String operation) {

        var lock = accountRepository.lockFor(accountId);

        lock.lock();

        try {
            Account account = accountRepository
                    .findById(accountId)
                    .orElseThrow();

            System.out.printf(
                    "[Thread-%02d] %-25s | Balance: %10s | Time: %s%n",
                    threadNumber,
                    operation,
                    account.getBalance(),
                    Instant.now()
            );

        } finally {
            lock.unlock();
        }
    }

    private void randomPause() {

        Thread.yield();

        try {
            Thread.sleep(
                    ThreadLocalRandom.current().nextInt(1, 15)
            );
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(exception);
        }
    }

    private TransactionDto createDto(String amount) {
        return new TransactionDto(
                null,
                accountId,
                null,
                new BigDecimal(amount),
                null,
                null,
                null
        );
    }
}
