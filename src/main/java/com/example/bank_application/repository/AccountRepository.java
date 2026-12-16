package com.example.bank_application.repository;

import com.example.bank_application.domain.Account;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

public interface AccountRepository {

    Account save(Account account);

    Optional<Account> findById(Long id);

    List<Account> findAll();

    ReentrantLock lockFor(Long accountId);

    boolean deleteById(Long id);
}
