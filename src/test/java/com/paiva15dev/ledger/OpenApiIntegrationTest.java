package com.paiva15dev.ledger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Garante que a documentação OpenAPI é gerada e lista os endpoints da API. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class OpenApiIntegrationTest {

    @Autowired
    WebApplicationContext context;

    @Test
    void apiDocsListsAllEndpoints() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).build();

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Ledger API"))
                .andExpect(jsonPath("$.paths['/accounts']").exists())
                .andExpect(jsonPath("$.paths['/accounts/{id}']").exists())
                .andExpect(jsonPath("$.paths['/transfers']").exists())
                .andExpect(jsonPath("$.paths['/accounts/{accountId}/entries']").exists());
    }

    @Test
    void errorResponsesAreDocumentedAsProblemDetail() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        String problemRef = "#/components/schemas/ProblemDetail";

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.schemas.ProblemDetail.properties.status").exists())
                .andExpect(jsonPath("$.paths['/transfers'].post.responses['422'].content['application/problem+json'].schema['$ref']")
                        .value(problemRef))
                .andExpect(jsonPath("$.paths['/accounts'].post.responses['400'].content['application/problem+json'].schema['$ref']")
                        .value(problemRef))
                // Cada status tem o próprio exemplo.
                .andExpect(jsonPath("$.paths['/accounts/{id}'].get.responses['404'].content['application/problem+json'].example.status")
                        .value(404))
                .andExpect(jsonPath("$.paths['/accounts/{id}'].get.responses['404'].content['application/problem+json'].example.title")
                        .value("Recurso não encontrado"))
                .andExpect(jsonPath("$.paths['/transfers'].post.responses['400'].content['application/problem+json'].example.errors")
                        .isArray())
                // Sucesso continua com o corpo do método, agora como application/json.
                .andExpect(jsonPath("$.paths['/accounts'].post.responses['201'].content['application/json']").exists());
    }
}
