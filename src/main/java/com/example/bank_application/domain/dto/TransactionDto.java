package com.example.bank_application.domain.dto;

import com.example.bank_application.domain.TransactionType;

import java.math.BigDecimal;
import java.time.Instant;

public record TransactionDto(
        Long id,
        Long sourceAccountId,
        Long targetAccountId,
        BigDecimal amount,
        TransactionType type,
        Instant createdAt,
        Long rollbackOfTransactionId
) {}
