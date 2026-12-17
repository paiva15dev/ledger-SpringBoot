package com.paiva15dev.ledger.transfer;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/transfers")
public class TransferController {

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    /** 201 quando a transferência foi executada; 200 quando é a repetição de uma já executada. */
    @PostMapping
    ResponseEntity<TransferResponse> transfer(
            @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 80) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) {
        TransferResult result = service.transfer(
                idempotencyKey, request.fromAccountId(), request.toAccountId(), request.amount());
        Transaction transaction = result.transaction();
        TransferResponse body = new TransferResponse(
                transaction.getId(),
                request.fromAccountId(),
                request.toAccountId(),
                request.amount(),
                transaction.getCreatedAt());
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(body);
    }
}
