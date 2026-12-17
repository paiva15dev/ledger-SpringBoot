package com.paiva15dev.ledger.transfer;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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

@Tag(name = "Transferências")
@RestController
@RequestMapping("/transfers")
public class TransferController {

    private final TransferService service;

    public TransferController(TransferService service) {
        this.service = service;
    }

    @Operation(
            summary = "Transfere um valor entre duas contas",
            description = """
                    Gera dois lançamentos (débito na origem, crédito no destino) na mesma transação.
                    Para depositar, use a conta externa 00000000-0000-0000-0000-000000000001 como origem.""")
    @ApiResponse(responseCode = "201", description = "Transferência executada")
    @ApiResponse(responseCode = "200", description = "Repetição de uma chave já usada: devolve o resultado original")
    @ApiResponse(responseCode = "400", description = "Corpo ou header inválido")
    @ApiResponse(responseCode = "404", description = "Conta de origem ou destino inexistente")
    @ApiResponse(responseCode = "409", description = "Idempotency-Key já usada com outro corpo")
    @ApiResponse(responseCode = "422", description = "Saldo insuficiente ou origem igual ao destino")
    @PostMapping
    ResponseEntity<TransferResponse> transfer(
            @Parameter(description = "Identificador único da operação, gerado pelo cliente (ex.: um UUID). "
                    + "Repita a mesma chave ao reenviar a mesma transferência.",
                    example = "3f2a8c1e-5b7d-4e90-a1c2-9d8e7f6a5b4c")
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
