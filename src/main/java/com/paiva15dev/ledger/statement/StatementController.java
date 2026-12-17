package com.paiva15dev.ledger.statement;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
    @GetMapping
    StatementPage statement(@PathVariable UUID accountId,
                            @RequestParam(required = false) @Positive Long before,
                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return service.statement(accountId, before, limit);
    }
}
