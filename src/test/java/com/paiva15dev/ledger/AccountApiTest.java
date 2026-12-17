package com.paiva15dev.ledger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.paiva15dev.ledger.account.Account;
import com.paiva15dev.ledger.account.AccountRepository;
import java.net.URI;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class AccountApiTest {

    private static final UUID EXTERNAL_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    WebApplicationContext context;

    @Autowired
    AccountRepository accounts;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void createsAccountWithZeroBalanceAndReadsItBack() throws Exception {
        String location = mockMvc.perform(post("/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"owner": "Maria"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.owner").value("Maria"))
                .andExpect(jsonPath("$.balance").value(0))
                .andReturn().getResponse().getHeader("Location");

        mockMvc.perform(get(URI.create(location)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.owner").value("Maria"))
                .andExpect(jsonPath("$.balance").value(0));
    }

    @Test
    void unknownAccountReturns404AsProblemDetail() throws Exception {
        mockMvc.perform(get("/accounts/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.title").value("Recurso não encontrado"));
    }

    @Test
    void blankOwnerIsRejected() throws Exception {
        mockMvc.perform(post("/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"owner": "  "}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void externalAccountExistsAndMayGoNegative() {
        Account external = accounts.findById(EXTERNAL_ID).orElseThrow();

        // Não verificamos o saldo: o banco é compartilhado entre as classes de teste,
        // e os depósitos feitos por outros testes já movimentaram a conta externa.
        assertThat(external.getOwner()).isEqualTo("EXTERNAL");
        assertThat(external.isAllowNegative()).isTrue();
    }
}
