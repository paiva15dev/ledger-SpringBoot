package com.paiva15dev.ledger.shared;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configuração da documentação exibida em /swagger-ui.html. */
@Configuration
public class OpenApiConfig {

    private static final String PROBLEM_JSON = "application/problem+json";

    @Bean
    OpenAPI ledgerOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Ledger API")
                .version("v1")
                .description("""
                        Carteira digital com livro-razão de partidas dobradas.

                        - Valores sempre em **centavos** (1050 = R$ 10,50).
                        - Depósitos são transferências que saem da conta externa \
                        `00000000-0000-0000-0000-000000000001`.
                        - Erros seguem o formato ProblemDetail (RFC 9457)."""));
    }

    /**
     * Sem isto, o springdoc supõe que toda resposta tem o mesmo corpo do método
     * (por exemplo, um 400 "devolvendo" uma conta). Aqui dizemos a regra da API:
     * toda resposta 4xx ou 5xx é um ProblemDetail.
     */
    @Bean
    OpenApiCustomizer problemDetailForErrors() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }
            openApi.getComponents().addSchemas("ProblemDetail", problemDetailSchema());
            Schema<?> reference = new Schema<>().$ref("#/components/schemas/ProblemDetail");

            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(operation ->
                    operation.getResponses().forEach((code, response) -> {
                        if (code.startsWith("4") || code.startsWith("5")) {
                            response.setContent(new Content()
                                    .addMediaType(PROBLEM_JSON, new MediaType().schema(reference)));
                        }
                    })));
        };
    }

    private static Schema<?> problemDetailSchema() {
        Schema<?> fieldError = new ObjectSchema()
                .addProperty("field", new StringSchema().example("owner"))
                .addProperty("message", new StringSchema().example("não deve estar em branco"));

        return new ObjectSchema()
                .description("Erro no formato RFC 9457")
                .addProperty("type", new StringSchema().example("about:blank"))
                .addProperty("title", new StringSchema().example("Regra de negócio violada"))
                .addProperty("status", new IntegerSchema().example(422))
                .addProperty("detail", new StringSchema().example("Saldo insuficiente na conta 6b1f..."))
                .addProperty("instance", new StringSchema().example("/transfers"))
                .addProperty("errors", new ArraySchema().items(fieldError)
                        .description("Presente só nos erros 400 de validação"));
    }
}
