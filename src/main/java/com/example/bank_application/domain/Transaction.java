package com.example.bank_application.domain;

import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Setter
@Getter
@EqualsAndHashCode
@ToString
public class Transaction {

    private Long id;
    private Long sourceAccountId;
    private Long targetAccountId;
    private BigDecimal amount;
    private TransactionType type;
    private Instant createdAt;
    private Long rollbackOfTransactionId;
}
