package com.paiva15dev.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.paiva15dev.ledger.account.Account;
import com.paiva15dev.ledger.account.AccountRepository;
import com.paiva15dev.ledger.transfer.Entry;
import com.paiva15dev.ledger.transfer.EntryRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class TransferIntegrationTest {

    private static final UUID EXTERNAL_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    WebApplicationContext context;

    @Autowired
    AccountRepository accounts;

    @Autowired
    EntryRepository entries;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void depositMovesMoneyFromExternalAccountAndWritesTwoEntries() throws Exception {
        UUID ana = newAccount("Ana");
        long externalBefore = balance(EXTERNAL_ID);

        String json = transfer(EXTERNAL_ID, ana, 10_000)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(10_000))
                .andReturn().getResponse().getContentAsString();

        assertThat(balance(ana)).isEqualTo(10_000);
        assertThat(balance(EXTERNAL_ID)).isEqualTo(externalBefore - 10_000);

        UUID transactionId = UUID.fromString(JsonPath.read(json, "$.transactionId"));
        List<Entry> created = entries.findByTransactionId(transactionId);
        assertThat(created).hasSize(2);
        assertThat(created).extracting(Entry::getAmount).containsExactlyInAnyOrder(-10_000L, 10_000L);
        assertThat(created).extracting(Entry::getAccountId).containsExactlyInAnyOrder(EXTERNAL_ID, ana);
    }

    @Test
    void transferBetweenAccountsUpdatesBothBalances() throws Exception {
        UUID ana = newAccount("Ana");
        UUID bia = newAccount("Bia");
        transfer(EXTERNAL_ID, ana, 10_000).andExpect(status().isCreated());

        transfer(ana, bia, 2_500).andExpect(status().isCreated());

        assertThat(balance(ana)).isEqualTo(7_500);
        assertThat(balance(bia)).isEqualTo(2_500);
    }

    @Test
    void insufficientFundsReturns422AndChangesNothing() throws Exception {
        UUID ana = newAccount("Ana");
        UUID bia = newAccount("Bia");
        transfer(EXTERNAL_ID, ana, 1_000).andExpect(status().isCreated());

        transfer(ana, bia, 1_001)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.title").value("Regra de negócio violada"));

        assertThat(balance(ana)).isEqualTo(1_000);
        assertThat(balance(bia)).isZero();
        assertThat(entries.countByAccountId(bia)).isZero();   // nada foi gravado
        assertThat(entries.countByAccountId(ana)).isEqualTo(1); // só o depósito
    }

    @Test
    void unknownAccountReturns404() throws Exception {
        UUID ana = newAccount("Ana");

        transfer(ana, UUID.randomUUID(), 100)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        transfer(UUID.randomUUID(), ana, 100)
                .andExpect(status().isNotFound());
    }

    @Test
    void sameAccountReturns422() throws Exception {
        UUID ana = newAccount("Ana");

        transfer(ana, ana, 100).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void nonPositiveAmountReturns400() throws Exception {
        UUID ana = newAccount("Ana");
        UUID bia = newAccount("Bia");

        transfer(ana, bia, 0).andExpect(status().isBadRequest());
        transfer(ana, bia, -50).andExpect(status().isBadRequest());
    }

    private UUID newAccount(String owner) {
        return accounts.save(new Account(owner, false)).getId();
    }

    private long balance(UUID accountId) {
        return accounts.findById(accountId).orElseThrow().getBalance();
    }

    private ResultActions transfer(UUID from, UUID to, long amount) throws Exception {
        String body = """
                {"fromAccountId": "%s", "toAccountId": "%s", "amount": %d}
                """.formatted(from, to, amount);
        return mockMvc.perform(post("/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
