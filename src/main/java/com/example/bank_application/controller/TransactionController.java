package com.example.bank_application.controller;

import com.example.bank_application.domain.dto.TransactionDto;
import com.example.bank_application.service.TransactionLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionLogService transactionLogService;

    @PostMapping("/deposit")
    public ResponseEntity<TransactionDto> deposit(
            @RequestBody TransactionDto dto
    ) {
        TransactionDto transaction =
                transactionLogService.deposit(dto);

        return ResponseEntity
                .created(URI.create("/api/transactions/" + transaction.id()))
                .body(transaction);
    }

    @PostMapping("/withdraw")
    public ResponseEntity<TransactionDto> withdraw(
            @RequestBody TransactionDto dto
    ) {
        TransactionDto transaction =
                transactionLogService.withdraw(dto);

        return ResponseEntity
                .created(URI.create("/api/transactions/" + transaction.id()))
                .body(transaction);
    }

    @PostMapping("/transfer")
    public ResponseEntity<TransactionDto> transfer(
            @RequestBody TransactionDto dto
    ) {
        TransactionDto transaction =
                transactionLogService.transfer(dto);

        return ResponseEntity
                .created(URI.create("/api/transactions/" + transaction.id()))
                .body(transaction);
    }

    @PostMapping("/{transactionId}/rollback")
    public ResponseEntity<TransactionDto> rollback(
            @PathVariable Long transactionId
    ) {
        TransactionDto transaction =
                transactionLogService.rollback(transactionId);

        return ResponseEntity
                .created(URI.create("/api/transactions/" + transaction.id()))
                .body(transaction);
    }
}
