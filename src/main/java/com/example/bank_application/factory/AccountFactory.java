package com.example.bank_application.factory;

import com.example.bank_application.domain.Account;
import com.example.bank_application.domain.dto.AccountDto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Instant;

@Component
public class AccountFactory {

    public Account toEntity(AccountDto dto) {
        return new Account(
                dto.owner(),
                BigDecimal.ZERO,
                Instant.now()
        );
    }

    public AccountDto toDto(Account account) {
        return new AccountDto(
                account.getId(),
                account.getOwner(),
                account.getBalance(),
                account.getCreatedAt()
        );
    }
}