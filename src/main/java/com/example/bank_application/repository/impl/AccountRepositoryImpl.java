package com.example.bank_application.repository.impl;

import com.example.bank_application.domain.Account;
import com.example.bank_application.repository.AccountRepository;
import com.example.bank_application.storage.AccountsStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;

@Repository
@RequiredArgsConstructor
public class AccountRepositoryImpl implements AccountRepository {

    private final AccountsStorage accountsStorage;
    private final AtomicLong idGenerator = new AtomicLong(0);

    @Override
    public Account save(Account account) {
        if (account.getId() == null) {
            account.setId(idGenerator.incrementAndGet());
        } else {
            idGenerator.accumulateAndGet(
                    account.getId(),
                    Math::max
            );
        }

        return accountsStorage.save(account);
    }

    @Override
    public Optional<Account> findById(Long id) {
        return accountsStorage.findById(id);
    }

    @Override
    public List<Account> findAll() {
        return accountsStorage.findAll();
    }

    @Override
    public ReentrantLock lockFor(Long accountId) {
        return accountsStorage.lockFor(accountId);
    }

    @Override
    public boolean deleteById(Long id) {
        return accountsStorage.deleteById(id);
    }
}
