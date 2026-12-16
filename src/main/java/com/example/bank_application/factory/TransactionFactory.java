package com.example.bank_application.factory;

import com.example.bank_application.domain.Transaction;
import com.example.bank_application.domain.dto.TransactionDto;
import org.springframework.stereotype.Component;

@Component
public class TransactionFactory {

    public Transaction toEntity(TransactionDto dto) {
        return Transaction.builder()
                .id(dto.id())
                .sourceAccountId(dto.sourceAccountId())
                .targetAccountId(dto.targetAccountId())
                .amount(dto.amount())
                .type(dto.type())
                .createdAt(dto.createdAt())
                .rollbackOfTransactionId(dto.rollbackOfTransactionId())
                .build();
    }

    public TransactionDto toDto(Transaction transaction) {
        return new TransactionDto(
                transaction.getId(),
                transaction.getSourceAccountId(),
                transaction.getTargetAccountId(),
                transaction.getAmount(),
                transaction.getType(),
                transaction.getCreatedAt(),
                transaction.getRollbackOfTransactionId()
        );
    }
}
