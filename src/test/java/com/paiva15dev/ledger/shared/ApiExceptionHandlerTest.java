package com.paiva15dev.ledger.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Teste unitário: sem Spring Boot e sem banco. O MockMvc "standalone" monta só um controller
 * de mentira (que lança exceções de propósito) e o nosso ApiExceptionHandler. Roda em milissegundos.
 */
class ApiExceptionHandlerTest {

    /**
     * Simula falhas que não dá para provocar facilmente pela API real.
     * Precisa de @RestController: sem ele o MockMvc standalone não registra as rotas.
     * Por ser uma classe aninhada em um teste, o @SpringBootTest dos outros testes não a carrega.
     */
    @RestController
    static class FailingController {

        @GetMapping("/boom")
        String boom() {
            throw new IllegalStateException("senha do banco: segredo123");
        }

        @GetMapping("/integrity")
        String integrity() {
            throw new DataIntegrityViolationException(
                    "ERROR: new row for relation \"accounts\" violates check constraint \"accounts_check\"");
        }
    }

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new FailingController())
                .setControllerAdvice(new ApiExceptionHandler())
                .build();
    }

    @Test
    void unexpectedErrorReturns500WithoutLeakingDetails() throws Exception {
        String json = mockMvc.perform(get("/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.title").value("Erro interno"))
                .andReturn().getResponse().getContentAsString();

        assertThat(json).doesNotContain("segredo123").doesNotContain("IllegalStateException");
    }

    @Test
    void databaseConstraintReturns409WithoutLeakingSql() throws Exception {
        String json = mockMvc.perform(get("/integrity"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andReturn().getResponse().getContentAsString();

        assertThat(json).doesNotContain("accounts_check").doesNotContain("relation");
    }
}
