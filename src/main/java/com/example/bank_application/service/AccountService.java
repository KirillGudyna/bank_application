package com.example.bank_application.service;

import com.example.bank_application.domain.Account;
import com.example.bank_application.domain.dto.AccountDto;
import com.example.bank_application.exception.ObjectNotFoundException;
import com.example.bank_application.factory.AccountFactory;
import com.example.bank_application.repository.AccountRepository;
import com.example.bank_application.repository.TransactionLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final TransactionLogRepository transactionLogRepository;
    private final AccountFactory accountFactory;

    public AccountDto createAccount(AccountDto dto) {
        if (dto == null || dto.owner() == null || dto.owner().isBlank()) {
            throw new IllegalArgumentException(
                    "Account owner cannot be empty"
            );
        }

        Account account = accountFactory.toEntity(dto);

        Account savedAccount = accountRepository.save(account);

        return accountFactory.toDto(savedAccount);
    }

    public AccountDto getAccountById(Long id) {
        Account account = getAccountEntityById(id);

        return accountFactory.toDto(account);
    }

    public List<AccountDto> getAllAccounts() {
        return accountRepository.findAll()
                .stream()
                .map(accountFactory::toDto)
                .toList();
    }

    public AccountDto getBalance(Long accountId) {
        ReentrantLock lock = accountRepository.lockFor(accountId);
        lock.lock();

        try {
            Account account = getAccountEntityById(accountId);

            return accountFactory.toDto(account);
        } finally {
            lock.unlock();
        }
    }

    public void deleteAccount(Long accountId) {
        ReentrantLock lock = accountRepository.lockFor(accountId);
        lock.lock();

        try {
            Account account = getAccountEntityById(accountId);

            if (account.getBalance().compareTo(BigDecimal.ZERO) != 0) {
                throw new IllegalStateException(
                        "Cannot delete account with non-zero balance"
                );
            }

            if (!transactionLogRepository.findByAccountId(accountId).isEmpty()) {
                throw new IllegalStateException(
                        "Cannot delete account with transaction history"
                );
            }

            accountRepository.deleteById(accountId);

        } finally {
            lock.unlock();
        }
    }

    private Account getAccountEntityById(Long id) {
        return accountRepository.findById(id)
                .orElseThrow(() -> new ObjectNotFoundException("Account", id));
    }
}