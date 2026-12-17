package com.paiva15dev.ledger.statement;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Extrato")
@RestController
@RequestMapping("/accounts/{accountId}/entries")
public class StatementController {

    private final StatementService service;

    public StatementController(StatementService service) {
        this.service = service;
    }

    /**
     * GET /accounts/{id}/entries?limit=20            -> primeira página (mais recentes)
     * GET /accounts/{id}/entries?limit=20&before=123 -> página seguinte, a partir do cursor
     */
    @Operation(summary = "Lista os lançamentos da conta, do mais novo para o mais antigo",
            description = "Paginação por cursor: envie o nextCursor da resposta em `before` para buscar a "
                    + "próxima página. nextCursor nulo significa que não há mais lançamentos.")
    @ApiResponse(responseCode = "200", description = "Página do extrato")
    @ApiResponse(responseCode = "400", description = "limit ou before inválido")
    @ApiResponse(responseCode = "404", description = "Conta inexistente")
    @GetMapping
    StatementPage statement(
            @PathVariable UUID accountId,
            @Parameter(description = "Cursor: id da última entry da página anterior")
            @RequestParam(required = false) @Positive Long before,
            @Parameter(description = "Itens por página (1 a 100)")
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return service.statement(accountId, before, limit);
    }
}
