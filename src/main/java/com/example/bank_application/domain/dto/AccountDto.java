package com.example.bank_application.domain.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record AccountDto(
        Long id,
        String owner,
        BigDecimal balance,
        Instant createdAt
) {}