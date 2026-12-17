package com.paiva15dev.ledger.statement;

import java.util.List;

/**
 * Uma página do extrato, da entry mais nova para a mais antiga.
 * nextCursor é o valor a mandar em ?before= para buscar a próxima página;
 * null quando não há mais nada.
 */
public record StatementPage(List<StatementEntry> items, Long nextCursor) {
}
