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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionLogServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionLogRepository transactionLogRepository;

    @Spy
    private TransactionFactory transactionFactory = new TransactionFactory();

    @InjectMocks
    private TransactionLogService transactionService;

    private Account account;
    private Account targetAccount;

    private ReentrantLock lock;
    private ReentrantLock accountLock;
    private ReentrantLock targetAccountLock;
    private ReentrantLock transactionLock;

    @BeforeEach
    void setUp() {
        account = Account.builder()
                .id(1L)
                .owner("John")
                .balance(new BigDecimal("100.00"))
                .createdAt(Instant.now())
                .build();

        targetAccount = Account.builder()
                .id(2L)
                .owner("Jane")
                .balance(new BigDecimal("50.00"))
                .createdAt(Instant.now())
                .build();

        accountLock = new ReentrantLock();
        targetAccountLock = new ReentrantLock();
        transactionLock = new ReentrantLock();
        lock = new ReentrantLock();
    }

    private TransactionDto createDto(
            Long sourceAccountId,
            Long targetAccountId,
            BigDecimal amount
    ) {
        return new TransactionDto(
                null,
                sourceAccountId,
                targetAccountId,
                amount,
                null,
                null,
                null
        );
    }

    // ========================= DEPOSIT =========================

    @Test
    void deposit_validAmountTest() {
        TransactionDto dto = createDto(
                1L,
                null,
                new BigDecimal("50.00")
        );

        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doAnswer(invocation -> invocation.getArgument(0))
                .when(transactionLogRepository).save(any(Transaction.class));

        TransactionDto result = transactionService.deposit(dto);

        assertEquals(new BigDecimal("150.00"), account.getBalance());

        assertEquals(TransactionType.DEPOSIT, result.type());
        assertEquals(1L, result.targetAccountId());
        assertNull(result.sourceAccountId());
        assertEquals(new BigDecimal("50.00"), result.amount());
        assertNotNull(result.createdAt());

        assertFalse(lock.isLocked());

        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
        verify(accountRepository).save(account);
        verify(transactionLogRepository).save(any(Transaction.class));
    }

    @Test
    void deposit_nullDtoTest() {
        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.deposit(null)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void deposit_nullAccountIdTest() {
        TransactionDto dto = createDto(
                null,
                null,
                new BigDecimal("50.00")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.deposit(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void deposit_zeroAmountTest() {
        TransactionDto dto = createDto(null, 1L, BigDecimal.ZERO);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.deposit(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void deposit_negativeAmountTest() {
        TransactionDto dto = createDto(
                null,
                1L,
                new BigDecimal("-10.00")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.deposit(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void deposit_nullAmountTest() {
        TransactionDto dto = createDto(null, 1L, null);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.deposit(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void deposit_accountNotFoundTest() {
        TransactionDto dto = createDto(
                1L,
                null,
                new BigDecimal("50.00")
        );

        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.empty())
                .when(accountRepository).findById(1L);

        assertThrows(
                ObjectNotFoundException.class,
                () -> transactionService.deposit(dto)
        );

        assertFalse(lock.isLocked());

        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
        verify(accountRepository, never()).save(any(Account.class));
        verify(transactionLogRepository, never()).save(any(Transaction.class));
    }

    @Test
    void deposit_concurrentCallsTest() throws Exception {
        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doAnswer(invocation -> invocation.getArgument(0))
                .when(transactionLogRepository).save(any(Transaction.class));

        int numberOfThreads = 10;
        BigDecimal depositAmount = new BigDecimal("10.00");

        TransactionDto dto = createDto(1L, null, depositAmount);

        ExecutorService executor =
                Executors.newFixedThreadPool(numberOfThreads);

        CountDownLatch ready = new CountDownLatch(numberOfThreads);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Future<?>[] futures = new Future[numberOfThreads];

            for (int i = 0; i < numberOfThreads; i++) {
                futures[i] = executor.submit(() -> {
                    ready.countDown();
                    start.await();

                    transactionService.deposit(dto);
                    return null;
                });
            }

            assertTrue(
                    ready.await(5, java.util.concurrent.TimeUnit.SECONDS)
            );

            start.countDown();

            for (Future<?> future : futures) {
                future.get();
            }

            assertEquals(
                    new BigDecimal("200.00"),
                    account.getBalance()
            );

            assertFalse(lock.isLocked());

            verify(accountRepository, times(numberOfThreads))
                    .lockFor(1L);

            verify(accountRepository, times(numberOfThreads))
                    .findById(1L);

            verify(accountRepository, times(numberOfThreads))
                    .save(account);

            verify(transactionLogRepository, times(numberOfThreads))
                    .save(any(Transaction.class));

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }

    // ========================= WITHDRAW =========================

    @Test
    void withdraw_validAmountTest() {
        TransactionDto dto = createDto(
                1L,
                null,
                new BigDecimal("40.00")
        );

        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doAnswer(invocation -> invocation.getArgument(0))
                .when(transactionLogRepository).save(any(Transaction.class));

        TransactionDto result = transactionService.withdraw(dto);

        assertEquals(new BigDecimal("60.00"), account.getBalance());

        assertEquals(TransactionType.WITHDRAWAL, result.type());
        assertEquals(1L, result.sourceAccountId());
        assertNull(result.targetAccountId());
        assertEquals(new BigDecimal("40.00"), result.amount());
        assertNotNull(result.createdAt());

        assertFalse(lock.isLocked());

        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
        verify(accountRepository).save(account);
        verify(transactionLogRepository).save(any(Transaction.class));
    }

    @Test
    void withdraw_nullDtoTest() {
        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.withdraw(null)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void withdraw_nullAccountIdTest() {
        TransactionDto dto = createDto(
                null,
                null,
                new BigDecimal("40.00")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.withdraw(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void withdraw_insufficientFundsTest() {
        TransactionDto dto = createDto(
                1L,
                null,
                new BigDecimal("150.00")
        );

        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        BigDecimal initialBalance = account.getBalance();

        assertThrows(
                InsufficientFundsException.class,
                () -> transactionService.withdraw(dto)
        );

        assertEquals(initialBalance, account.getBalance());
        assertFalse(lock.isLocked());

        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionLogRepository);
    }

    @Test
    void withdraw_zeroAmountTest() {
        TransactionDto dto = createDto(1L, null, BigDecimal.ZERO);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.withdraw(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void withdraw_negativeAmountTest() {
        TransactionDto dto = createDto(
                1L,
                null,
                new BigDecimal("-10.00")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.withdraw(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void withdraw_nullAmountTest() {
        TransactionDto dto = createDto(1L, null, null);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.withdraw(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void withdraw_accountNotFoundTest() {
        TransactionDto dto = createDto(
                1L,
                null,
                new BigDecimal("40.00")
        );

        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.empty())
                .when(accountRepository).findById(1L);

        assertThrows(
                ObjectNotFoundException.class,
                () -> transactionService.withdraw(dto)
        );

        assertFalse(lock.isLocked());

        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionLogRepository);
    }

    // ========================= TRANSFER =========================

    @Test
    void transfer_validAmountTest() {
        TransactionDto dto = createDto(
                1L,
                2L,
                new BigDecimal("30.00")
        );

        doReturn(lock).when(accountRepository).lockFor(1L);
        doReturn(targetAccountLock).when(accountRepository).lockFor(2L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doReturn(Optional.of(targetAccount))
                .when(accountRepository).findById(2L);

        doAnswer(invocation -> invocation.getArgument(0))
                .when(transactionLogRepository).save(any(Transaction.class));

        TransactionDto result = transactionService.transfer(dto);

        assertEquals(new BigDecimal("70.00"), account.getBalance());
        assertEquals(new BigDecimal("80.00"), targetAccount.getBalance());

        assertEquals(TransactionType.TRANSFER, result.type());
        assertEquals(1L, result.sourceAccountId());
        assertEquals(2L, result.targetAccountId());
        assertEquals(new BigDecimal("30.00"), result.amount());
        assertNotNull(result.createdAt());

        assertFalse(lock.isLocked());
        assertFalse(targetAccountLock.isLocked());

        verify(accountRepository).lockFor(1L);
        verify(accountRepository).lockFor(2L);
        verify(accountRepository).findById(1L);
        verify(accountRepository).findById(2L);
        verify(accountRepository).save(account);
        verify(accountRepository).save(targetAccount);
        verify(transactionLogRepository).save(any(Transaction.class));
    }

    @Test
    void transfer_nullDtoTest() {
        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.transfer(null)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void transfer_insufficientFundsTest() {
        TransactionDto dto = createDto(
                1L,
                2L,
                new BigDecimal("150.00")
        );

        doReturn(lock).when(accountRepository).lockFor(1L);
        doReturn(targetAccountLock).when(accountRepository).lockFor(2L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doReturn(Optional.of(targetAccount))
                .when(accountRepository).findById(2L);

        assertThrows(
                InsufficientFundsException.class,
                () -> transactionService.transfer(dto)
        );

        assertEquals(new BigDecimal("100.00"), account.getBalance());
        assertEquals(new BigDecimal("50.00"), targetAccount.getBalance());

        assertFalse(lock.isLocked());
        assertFalse(targetAccountLock.isLocked());

        verify(accountRepository).findById(1L);
        verify(accountRepository).findById(2L);
        verify(accountRepository, never()).save(any(Account.class));
        verifyNoInteractions(transactionLogRepository);
    }

    @Test
    void transfer_sameAccountTest() {
        TransactionDto dto = createDto(
                1L,
                1L,
                new BigDecimal("10.00")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.transfer(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void transfer_nullAccountIdTest() {
        TransactionDto dto = createDto(
                null,
                2L,
                new BigDecimal("10.00")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.transfer(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void transfer_zeroAmountTest() {
        TransactionDto dto = createDto(1L, 2L, BigDecimal.ZERO);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.transfer(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void transfer_negativeAmountTest() {
        TransactionDto dto = createDto(
                1L,
                2L,
                new BigDecimal("-10.00")
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.transfer(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void transfer_nullAmountTest() {
        TransactionDto dto = createDto(1L, 2L, null);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.transfer(dto)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    // ========================= ROLLBACK =========================

    @Test
    void rollback_depositTest() {
        Transaction original = Transaction.builder()
                .id(100L)
                .sourceAccountId(null)
                .targetAccountId(1L)
                .amount(new BigDecimal("30.00"))
                .type(TransactionType.DEPOSIT)
                .createdAt(Instant.now())
                .build();

        doReturn(transactionLock)
                .when(transactionLogRepository).lockFor(100L);

        doReturn(Optional.of(original))
                .when(transactionLogRepository).findById(100L);

        doReturn(false)
                .when(transactionLogRepository)
                .existsByRollbackOfTransactionId(100L);

        doReturn(accountLock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doAnswer(invocation -> invocation.getArgument(0))
                .when(transactionLogRepository).save(any(Transaction.class));

        TransactionDto result = transactionService.rollback(100L);

        assertEquals(new BigDecimal("70.00"), account.getBalance());

        assertEquals(TransactionType.ROLLBACK, result.type());
        assertEquals(100L, result.rollbackOfTransactionId());
        assertEquals(1L, result.targetAccountId());
        assertEquals(new BigDecimal("30.00"), result.amount());

        assertFalse(transactionLock.isLocked());
        assertFalse(accountLock.isLocked());

        verify(transactionLogRepository).lockFor(100L);
        verify(transactionLogRepository).findById(100L);
        verify(transactionLogRepository).existsByRollbackOfTransactionId(100L);
        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
        verify(accountRepository).save(account);
        verify(transactionLogRepository).save(any(Transaction.class));
    }

    @Test
    void rollback_withdrawalTest() {
        Transaction original = Transaction.builder()
                .id(100L)
                .sourceAccountId(1L)
                .targetAccountId(null)
                .amount(new BigDecimal("30.00"))
                .type(TransactionType.WITHDRAWAL)
                .createdAt(Instant.now())
                .build();

        doReturn(transactionLock)
                .when(transactionLogRepository).lockFor(100L);

        doReturn(Optional.of(original))
                .when(transactionLogRepository).findById(100L);

        doReturn(false)
                .when(transactionLogRepository)
                .existsByRollbackOfTransactionId(100L);

        doReturn(accountLock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doAnswer(invocation -> invocation.getArgument(0))
                .when(transactionLogRepository).save(any(Transaction.class));

        TransactionDto result = transactionService.rollback(100L);

        assertEquals(new BigDecimal("130.00"), account.getBalance());

        assertEquals(TransactionType.ROLLBACK, result.type());
        assertEquals(100L, result.rollbackOfTransactionId());
        assertEquals(1L, result.sourceAccountId());
        assertNull(result.targetAccountId());
        assertEquals(new BigDecimal("30.00"), result.amount());

        assertFalse(transactionLock.isLocked());
        assertFalse(accountLock.isLocked());

        verify(transactionLogRepository).lockFor(100L);
        verify(transactionLogRepository).findById(100L);
        verify(transactionLogRepository).existsByRollbackOfTransactionId(100L);
        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
        verify(accountRepository).save(account);
        verify(transactionLogRepository).save(any(Transaction.class));
    }

    @Test
    void rollback_transferTest() {
        Transaction original = Transaction.builder()
                .id(100L)
                .sourceAccountId(1L)
                .targetAccountId(2L)
                .amount(new BigDecimal("30.00"))
                .type(TransactionType.TRANSFER)
                .createdAt(Instant.now())
                .build();

        doReturn(transactionLock)
                .when(transactionLogRepository).lockFor(100L);

        doReturn(Optional.of(original))
                .when(transactionLogRepository).findById(100L);

        doReturn(false)
                .when(transactionLogRepository)
                .existsByRollbackOfTransactionId(100L);

        doReturn(accountLock)
                .when(accountRepository).lockFor(1L);

        doReturn(targetAccountLock)
                .when(accountRepository).lockFor(2L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doReturn(Optional.of(targetAccount))
                .when(accountRepository).findById(2L);

        doAnswer(invocation -> invocation.getArgument(0))
                .when(transactionLogRepository).save(any(Transaction.class));

        TransactionDto result = transactionService.rollback(100L);

        assertEquals(new BigDecimal("130.00"), account.getBalance());
        assertEquals(new BigDecimal("20.00"), targetAccount.getBalance());

        assertEquals(TransactionType.ROLLBACK, result.type());
        assertEquals(100L, result.rollbackOfTransactionId());
        assertEquals(1L, result.sourceAccountId());
        assertEquals(2L, result.targetAccountId());
        assertEquals(new BigDecimal("30.00"), result.amount());

        assertFalse(transactionLock.isLocked());
        assertFalse(accountLock.isLocked());
        assertFalse(targetAccountLock.isLocked());

        verify(transactionLogRepository).lockFor(100L);
        verify(transactionLogRepository).findById(100L);
        verify(transactionLogRepository).existsByRollbackOfTransactionId(100L);
        verify(accountRepository).lockFor(1L);
        verify(accountRepository).lockFor(2L);
        verify(accountRepository).findById(1L);
        verify(accountRepository).findById(2L);
        verify(accountRepository).save(account);
        verify(accountRepository).save(targetAccount);
        verify(transactionLogRepository).save(any(Transaction.class));
    }

    @Test
    void rollback_alreadyRolledBackTest() {
        Transaction original = Transaction.builder()
                .id(100L)
                .sourceAccountId(null)
                .targetAccountId(1L)
                .amount(new BigDecimal("30.00"))
                .type(TransactionType.DEPOSIT)
                .createdAt(Instant.now())
                .build();

        doReturn(transactionLock)
                .when(transactionLogRepository).lockFor(100L);

        doReturn(Optional.of(original))
                .when(transactionLogRepository).findById(100L);

        doReturn(true)
                .when(transactionLogRepository)
                .existsByRollbackOfTransactionId(100L);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.rollback(100L)
        );

        assertEquals(new BigDecimal("100.00"), account.getBalance());
        assertFalse(transactionLock.isLocked());

        verify(transactionLogRepository).lockFor(100L);
        verify(transactionLogRepository).findById(100L);
        verify(transactionLogRepository).existsByRollbackOfTransactionId(100L);

        verifyNoInteractions(accountRepository);
        verify(transactionLogRepository, never()).save(any(Transaction.class));
    }

    @Test
    void rollback_transactionNotFoundTest() {
        doReturn(transactionLock)
                .when(transactionLogRepository).lockFor(100L);

        doReturn(Optional.empty())
                .when(transactionLogRepository).findById(100L);

        assertThrows(
                ObjectNotFoundException.class,
                () -> transactionService.rollback(100L)
        );

        assertFalse(transactionLock.isLocked());

        verify(transactionLogRepository).lockFor(100L);
        verify(transactionLogRepository).findById(100L);

        verify(transactionLogRepository, never())
                .existsByRollbackOfTransactionId(anyLong());

        verify(transactionLogRepository, never())
                .save(any(Transaction.class));

        verifyNoInteractions(accountRepository);
    }

    @Test
    void rollback_nullTransactionIdTest() {
        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.rollback(null)
        );

        verifyNoInteractions(accountRepository, transactionLogRepository);
    }

    @Test
    void rollback_rollbackTransactionTest() {
        Transaction original = Transaction.builder()
                .id(100L)
                .sourceAccountId(1L)
                .targetAccountId(null)
                .amount(new BigDecimal("30.00"))
                .type(TransactionType.ROLLBACK)
                .rollbackOfTransactionId(50L)
                .createdAt(Instant.now())
                .build();

        doReturn(transactionLock)
                .when(transactionLogRepository).lockFor(100L);

        doReturn(Optional.of(original))
                .when(transactionLogRepository).findById(100L);

        assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.rollback(100L)
        );

        assertFalse(transactionLock.isLocked());

        verify(transactionLogRepository).lockFor(100L);
        verify(transactionLogRepository).findById(100L);

        verify(transactionLogRepository, never())
                .existsByRollbackOfTransactionId(anyLong());

        verify(transactionLogRepository, never())
                .save(any(Transaction.class));

        verifyNoInteractions(accountRepository);
    }

    @Test
    void rollback_depositInsufficientFundsTest() {
        Transaction original = Transaction.builder()
                .id(100L)
                .sourceAccountId(null)
                .targetAccountId(1L)
                .amount(new BigDecimal("150.00"))
                .type(TransactionType.DEPOSIT)
                .createdAt(Instant.now())
                .build();

        doReturn(transactionLock)
                .when(transactionLogRepository).lockFor(100L);

        doReturn(Optional.of(original))
                .when(transactionLogRepository).findById(100L);

        doReturn(false)
                .when(transactionLogRepository)
                .existsByRollbackOfTransactionId(100L);

        doReturn(accountLock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        assertThrows(
                InsufficientFundsException.class,
                () -> transactionService.rollback(100L)
        );

        assertEquals(new BigDecimal("100.00"), account.getBalance());

        assertFalse(transactionLock.isLocked());
        assertFalse(accountLock.isLocked());

        verify(accountRepository).findById(1L);
        verify(accountRepository, never()).save(any(Account.class));

        verify(transactionLogRepository, never())
                .save(any(Transaction.class));
    }

    @Test
    void rollback_transferInsufficientFundsTest() {
        Transaction original = Transaction.builder()
                .id(100L)
                .sourceAccountId(1L)
                .targetAccountId(2L)
                .amount(new BigDecimal("80.00"))
                .type(TransactionType.TRANSFER)
                .createdAt(Instant.now())
                .build();

        targetAccount.setBalance(new BigDecimal("20.00"));

        doReturn(transactionLock)
                .when(transactionLogRepository).lockFor(100L);

        doReturn(Optional.of(original))
                .when(transactionLogRepository).findById(100L);

        doReturn(false)
                .when(transactionLogRepository)
                .existsByRollbackOfTransactionId(100L);

        doReturn(accountLock)
                .when(accountRepository).lockFor(1L);

        doReturn(targetAccountLock)
                .when(accountRepository).lockFor(2L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doReturn(Optional.of(targetAccount))
                .when(accountRepository).findById(2L);

        assertThrows(
                InsufficientFundsException.class,
                () -> transactionService.rollback(100L)
        );

        assertEquals(new BigDecimal("100.00"), account.getBalance());
        assertEquals(new BigDecimal("20.00"), targetAccount.getBalance());

        assertFalse(transactionLock.isLocked());
        assertFalse(accountLock.isLocked());
        assertFalse(targetAccountLock.isLocked());

        verify(accountRepository).findById(1L);
        verify(accountRepository).findById(2L);

        verify(accountRepository, never()).save(any(Account.class));

        verify(transactionLogRepository, never())
                .save(any(Transaction.class));
    }

    @Test
    void rollback_concurrentCallsTest() throws Exception {
        Transaction original = Transaction.builder()
                .id(100L)
                .sourceAccountId(null)
                .targetAccountId(1L)
                .amount(new BigDecimal("30.00"))
                .type(TransactionType.DEPOSIT)
                .createdAt(Instant.now())
                .build();

        doReturn(transactionLock)
                .when(transactionLogRepository).lockFor(100L);

        doReturn(Optional.of(original))
                .when(transactionLogRepository).findById(100L);

        // Первый поток видит отсутствие отмены,
        // второй после ожидания блокировки видит существующую отмену.
        doReturn(false, true)
                .when(transactionLogRepository)
                .existsByRollbackOfTransactionId(100L);

        doReturn(accountLock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doAnswer(invocation -> invocation.getArgument(0))
                .when(transactionLogRepository).save(any(Transaction.class));

        int numberOfThreads = 2;

        ExecutorService executor =
                Executors.newFixedThreadPool(numberOfThreads);

        CountDownLatch ready = new CountDownLatch(numberOfThreads);
        CountDownLatch start = new CountDownLatch(1);

        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger failureCount = new AtomicInteger();

        try {
            Future<?>[] futures = new Future[numberOfThreads];

            for (int i = 0; i < numberOfThreads; i++) {
                futures[i] = executor.submit(() -> {
                    ready.countDown();
                    start.await();

                    try {
                        transactionService.rollback(100L);
                        successCount.incrementAndGet();
                    } catch (IllegalArgumentException exception) {
                        failureCount.incrementAndGet();
                    }

                    return null;
                });
            }

            assertTrue(
                    ready.await(5, java.util.concurrent.TimeUnit.SECONDS)
            );

            start.countDown();

            for (Future<?> future : futures) {
                future.get();
            }

            assertEquals(1, successCount.get());
            assertEquals(1, failureCount.get());

            assertEquals(new BigDecimal("70.00"), account.getBalance());

            assertFalse(transactionLock.isLocked());
            assertFalse(accountLock.isLocked());

            verify(transactionLogRepository, times(2))
                    .lockFor(100L);

            verify(transactionLogRepository, times(2))
                    .findById(100L);

            verify(transactionLogRepository, times(2))
                    .existsByRollbackOfTransactionId(100L);

            verify(accountRepository, times(1))
                    .save(account);

            verify(transactionLogRepository, times(1))
                    .save(any(Transaction.class));

        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }
}