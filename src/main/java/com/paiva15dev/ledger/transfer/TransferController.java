package com.paiva15dev.ledger.transfer;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/transfers")
public class TransferController {

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TransferResponse transfer(@Valid @RequestBody TransferRequest request) {
        Transaction transaction = service.transfer(
                request.fromAccountId(), request.toAccountId(), request.amount());
        return new TransferResponse(
                transaction.getId(),
                request.fromAccountId(),
                request.toAccountId(),
                request.amount(),
                transaction.getCreatedAt());
    }
}
