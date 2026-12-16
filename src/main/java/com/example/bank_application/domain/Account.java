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
public class Account {
    private Long id;
    private String owner;
    private BigDecimal balance;
    private Instant createdAt;

    public Account(String owner,
                   BigDecimal balance,
                   Instant createdAt) {
        this.owner = owner;
        this.balance = balance;
        this.createdAt = createdAt;
    }
}
