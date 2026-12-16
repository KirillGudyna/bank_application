package com.example.bank_application.controller;

import com.example.bank_application.domain.Account;
import com.example.bank_application.domain.dto.AccountDto;
import com.example.bank_application.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/test-data")
@RequiredArgsConstructor
public class TestDataController {

    private final AccountRepository accountRepository;

    @PostMapping("/accounts")
    public ResponseEntity<List<AccountDto>> createTestAccounts() {

        List<AccountDto> accounts = new ArrayList<>();

        for (int i = 1; i <= 3; i++) {

            Account account = new Account(
                    "Test User " + i,
                    new BigDecimal("500.00"),
                    Instant.now()
            );

            Account savedAccount = accountRepository.save(account);

            accounts.add(new AccountDto(
                    savedAccount.getId(),
                    savedAccount.getOwner(),
                    savedAccount.getBalance(),
                    savedAccount.getCreatedAt()
            ));
        }

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(accounts);
    }
}