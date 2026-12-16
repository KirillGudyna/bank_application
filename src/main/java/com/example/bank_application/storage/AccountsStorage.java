package com.example.bank_application.storage;

import com.example.bank_application.domain.Account;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

@Component
public class AccountsStorage {

    private final ConcurrentHashMap<Long, Account> accounts =
            new ConcurrentHashMap<>();

    private final ConcurrentHashMap<Long, ReentrantLock> accountLocks =
            new ConcurrentHashMap<>();

    public Account save(Account account) {
        accounts.put(account.getId(), account);
        return account;
    }

    public Optional<Account> findById(Long id) {
        return Optional.ofNullable(accounts.get(id));
    }

    public List<Account> findAll() {
        return List.copyOf(accounts.values());
    }

    public ReentrantLock lockFor(Long accountId) {
        return accountLocks.computeIfAbsent(
                accountId,
                ignored -> new ReentrantLock()
        );
    }

    public boolean deleteById(Long id) {
        return accounts.remove(id) != null;
    }
}
