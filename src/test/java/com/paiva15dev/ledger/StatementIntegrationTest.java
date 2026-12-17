package com.paiva15dev.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import com.paiva15dev.ledger.account.Account;
import com.paiva15dev.ledger.account.AccountRepository;
import com.paiva15dev.ledger.transfer.TransferService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class StatementIntegrationTest {

    private static final UUID EXTERNAL_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    WebApplicationContext context;

    @Autowired
    AccountRepository accounts;

    @Autowired
    TransferService transfers;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void walksThroughAllPagesNewestFirstWithoutGapsOrDuplicates() throws Exception {
        UUID ana = newAccount("Ana");
        for (long amount = 100; amount <= 500; amount += 100) {
            deposit(ana, amount); // 100, 200, 300, 400, 500
        }

        List<Long> amounts = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        Long cursor = null;
        int pages = 0;
        do {
            String json = page(ana, cursor, 2);
            List<Number> pageIds = JsonPath.read(json, "$.items[*].id");
            List<Number> pageAmounts = JsonPath.read(json, "$.items[*].amount");
            pageIds.forEach(id -> ids.add(id.longValue()));
            pageAmounts.forEach(a -> amounts.add(a.longValue()));
            cursor = nextCursor(json);
            pages++;
        } while (cursor != null);

        assertThat(pages).isEqualTo(3);                                 // 2 + 2 + 1
        assertThat(amounts).containsExactly(500L, 400L, 300L, 200L, 100L); // mais nova primeiro
        assertThat(ids).doesNotHaveDuplicates().isSortedAccordingTo((a, b) -> Long.compare(b, a));
    }

    @Test
    void newEntriesBetweenPagesDoNotShiftThePagination() throws Exception {
        UUID ana = newAccount("Ana");
        for (long amount = 100; amount <= 400; amount += 100) {
            deposit(ana, amount); // 100, 200, 300, 400
        }

        String first = page(ana, null, 2);
        List<Number> firstAmounts = JsonPath.read(first, "$.items[*].amount");
        assertThat(firstAmounts).extracting(Number::longValue).containsExactly(400L, 300L);

        // Chega um lançamento novo enquanto o cliente está lendo.
        deposit(ana, 999);

        // Com OFFSET, a página 2 repetiria o 300. Com cursor, ela continua de onde parou.
        String second = page(ana, nextCursor(first), 2);
        List<Number> secondAmounts = JsonPath.read(second, "$.items[*].amount");
        assertThat(secondAmounts).extracting(Number::longValue).containsExactly(200L, 100L);
        assertThat(nextCursor(second)).isNull();
    }

    @Test
    void itemsCarryTransactionAndDateAndOnlyBelongToTheAccount() throws Exception {
        UUID ana = newAccount("Ana");
        UUID bia = newAccount("Bia");
        deposit(ana, 1_000);
        UUID transactionId = transfers.transfer(UUID.randomUUID().toString(), ana, bia, 300)
                .transaction().getId();

        mockMvc.perform(get("/accounts/{id}/entries", ana))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].amount").value(-300))
                .andExpect(jsonPath("$.items[0].transactionId").value(transactionId.toString()))
                .andExpect(jsonPath("$.items[0].createdAt").exists())
                .andExpect(jsonPath("$.items[1].amount").value(1_000));

        mockMvc.perform(get("/accounts/{id}/entries", bia))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].amount").value(300));
    }

    @Test
    void emptyAccountReturnsEmptyPage() throws Exception {
        UUID ana = newAccount("Ana");

        String json = page(ana, null, 20);

        List<Object> items = JsonPath.read(json, "$.items");
        assertThat(items).isEmpty();
        assertThat(nextCursor(json)).isNull();
    }

    @Test
    void unknownAccountReturns404() throws Exception {
        mockMvc.perform(get("/accounts/{id}/entries", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void invalidLimitOrCursorReturns400() throws Exception {
        UUID ana = newAccount("Ana");

        mockMvc.perform(get("/accounts/{id}/entries", ana).param("limit", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/accounts/{id}/entries", ana).param("limit", "101"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/accounts/{id}/entries", ana).param("before", "-1"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/accounts/{id}/entries", ana).param("before", "abc"))
                .andExpect(status().isBadRequest());
    }

    // ---------- helpers ----------

    private UUID newAccount(String owner) {
        return accounts.save(new Account(owner, false)).getId();
    }

    private void deposit(UUID accountId, long amount) {
        transfers.transfer(UUID.randomUUID().toString(), EXTERNAL_ID, accountId, amount);
    }

    private String page(UUID accountId, Long before, int limit) throws Exception {
        var request = get("/accounts/{id}/entries", accountId).param("limit", String.valueOf(limit));
        if (before != null) {
            request.param("before", before.toString());
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    /** Lê nextCursor aceitando tanto "nextCursor": null quanto o campo ausente. */
    private static Long nextCursor(String json) {
        try {
            Number value = JsonPath.read(json, "$.nextCursor");
            return value == null ? null : value.longValue();
        } catch (PathNotFoundException e) {
            return null;
        }
    }
}
