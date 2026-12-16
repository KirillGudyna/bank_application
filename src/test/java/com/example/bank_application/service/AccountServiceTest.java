package com.example.bank_application.service;

import com.example.bank_application.domain.Account;
import com.example.bank_application.domain.dto.AccountDto;
import com.example.bank_application.exception.ObjectNotFoundException;
import com.example.bank_application.factory.AccountFactory;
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
import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionLogRepository transactionLogRepository;

    @Spy
    private AccountFactory accountFactory = new AccountFactory();

    @InjectMocks
    private AccountService accountService;

    private Account account;
    private ReentrantLock lock;

    @BeforeEach
    void setUp() {
        account = Account.builder()
                .id(1L)
                .owner("John")
                .balance(new BigDecimal("100.00"))
                .createdAt(Instant.now())
                .build();

        lock = new ReentrantLock();
    }

    @Test
    void createAccount_validOwnerTest() {
        AccountDto dto = new AccountDto(
                null,
                "Jane",
                null,
                null
        );

        doAnswer(invocation -> {
            Account saved = invocation.getArgument(0);
            saved.setId(2L);
            return saved;
        }).when(accountRepository).save(any(Account.class));

        AccountDto result = accountService.createAccount(dto);

        assertEquals(2L, result.id());
        assertEquals("Jane", result.owner());
        assertEquals(BigDecimal.ZERO, result.balance());
        assertNotNull(result.createdAt());

        verify(accountRepository).save(any(Account.class));
    }

    @Test
    void createAccount_nullDtoTest() {
        assertThrows(
                IllegalArgumentException.class,
                () -> accountService.createAccount(null)
        );

        verifyNoInteractions(accountRepository);
    }

    @Test
    void createAccount_nullOwnerTest() {
        AccountDto dto = new AccountDto(
                null,
                null,
                null,
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountService.createAccount(dto)
        );

        verifyNoInteractions(accountRepository);
    }

    @Test
    void createAccount_blankOwnerTest() {
        AccountDto dto = new AccountDto(
                null,
                "   ",
                null,
                null
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> accountService.createAccount(dto)
        );

        verifyNoInteractions(accountRepository);
    }

    @Test
    void getAccountById_existingAccountTest() {
        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        AccountDto result = accountService.getAccountById(1L);

        assertEquals(1L, result.id());
        assertEquals("John", result.owner());
        assertEquals(new BigDecimal("100.00"), result.balance());

        verify(accountRepository).findById(1L);
    }

    @Test
    void getAccountById_accountNotFoundTest() {
        doReturn(Optional.empty())
                .when(accountRepository).findById(1L);

        assertThrows(
                ObjectNotFoundException.class,
                () -> accountService.getAccountById(1L)
        );

        verify(accountRepository).findById(1L);
    }

    @Test
    void getAllAccounts_accountsExistTest() {
        Account secondAccount = Account.builder()
                .id(2L)
                .owner("Jane")
                .balance(new BigDecimal("50.00"))
                .createdAt(Instant.now())
                .build();

        doReturn(List.of(account, secondAccount))
                .when(accountRepository).findAll();

        List<AccountDto> result = accountService.getAllAccounts();

        assertEquals(2, result.size());

        assertEquals(1L, result.get(0).id());
        assertEquals("John", result.get(0).owner());

        assertEquals(2L, result.get(1).id());
        assertEquals("Jane", result.get(1).owner());

        verify(accountRepository).findAll();
    }

    @Test
    void getAllAccounts_noAccountsTest() {
        doReturn(List.of())
                .when(accountRepository).findAll();

        List<AccountDto> result = accountService.getAllAccounts();

        assertTrue(result.isEmpty());

        verify(accountRepository).findAll();
    }

    @Test
    void getBalance_existingAccountTest() {
        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        AccountDto result = accountService.getBalance(1L);

        assertEquals(1L, result.id());
        assertEquals(new BigDecimal("100.00"), result.balance());
        assertFalse(lock.isLocked());

        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
    }

    @Test
    void getBalance_accountNotFoundTest() {
        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.empty())
                .when(accountRepository).findById(1L);

        assertThrows(
                ObjectNotFoundException.class,
                () -> accountService.getBalance(1L)
        );

        assertFalse(lock.isLocked());

        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
    }

    @Test
    void deleteAccount_zeroBalanceWithoutTransactionsTest() {
        account.setBalance(BigDecimal.ZERO);

        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doReturn(List.of())
                .when(transactionLogRepository).findByAccountId(1L);

        doReturn(true)
                .when(accountRepository).deleteById(1L);

        assertDoesNotThrow(
                () -> accountService.deleteAccount(1L)
        );

        assertFalse(lock.isLocked());

        verify(accountRepository).lockFor(1L);
        verify(accountRepository).findById(1L);
        verify(transactionLogRepository).findByAccountId(1L);
        verify(accountRepository).deleteById(1L);
    }

    @Test
    void deleteAccount_nonZeroBalanceTest() {
        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        assertThrows(
                IllegalStateException.class,
                () -> accountService.deleteAccount(1L)
        );

        assertFalse(lock.isLocked());

        verify(accountRepository).findById(1L);
        verifyNoInteractions(transactionLogRepository);
        verify(accountRepository, never()).deleteById(anyLong());
    }

    @Test
    void deleteAccount_transactionHistoryExistsTest() {
        account.setBalance(BigDecimal.ZERO);

        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.of(account))
                .when(accountRepository).findById(1L);

        doReturn(List.of(mock(
                com.example.bank_application.domain.Transaction.class
        )))
                .when(transactionLogRepository).findByAccountId(1L);

        assertThrows(
                IllegalStateException.class,
                () -> accountService.deleteAccount(1L)
        );

        assertFalse(lock.isLocked());

        verify(accountRepository).findById(1L);
        verify(transactionLogRepository).findByAccountId(1L);
        verify(accountRepository, never()).deleteById(anyLong());
    }

    @Test
    void deleteAccount_accountNotFoundTest() {
        doReturn(lock)
                .when(accountRepository).lockFor(1L);

        doReturn(Optional.empty())
                .when(accountRepository).findById(1L);

        assertThrows(
                ObjectNotFoundException.class,
                () -> accountService.deleteAccount(1L)
        );

        assertFalse(lock.isLocked());

        verify(accountRepository).findById(1L);
        verifyNoInteractions(transactionLogRepository);
        verify(accountRepository, never()).deleteById(anyLong());
    }
}