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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Configuração da documentação exibida em /swagger-ui.html. */
@Configuration
public class OpenApiConfig {

    private static final String PROBLEM_JSON = "application/problem+json";

    /** Mesmos títulos que o ApiExceptionHandler usa em cada status. */
    private static final Map<String, String> TITLES = Map.of(
            "400", "Requisição inválida",
            "404", "Recurso não encontrado",
            "409", "Conflito",
            "422", "Regra de negócio violada",
            "500", "Erro interno");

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

            openApi.getPaths().forEach((url, path) -> path.readOperations().forEach(operation ->
                    operation.getResponses().forEach((code, response) -> {
                        if (code.startsWith("4") || code.startsWith("5")) {
                            MediaType problem = new MediaType()
                                    .schema(reference)
                                    .example(example(code, response.getDescription(), url));
                            response.setContent(new Content().addMediaType(PROBLEM_JSON, problem));
                        }
                    })));
        };
    }

    /**
     * Um exemplo próprio para cada status, montado com a descrição do @ApiResponse.
     * Sem isso, todos os erros mostrariam o mesmo exemplo (um 404 aparecendo como 422).
     */
    private static Map<String, Object> example(String code, String description, String url) {
        Map<String, Object> example = new LinkedHashMap<>();
        example.put("type", "about:blank");
        example.put("title", TITLES.getOrDefault(code, "Erro"));
        example.put("status", Integer.parseInt(code));
        example.put("detail", description);
        example.put("instance", url);
        if (code.equals("400")) {
            example.put("errors", List.of(Map.of("field", "amount", "message", "deve ser maior que 0")));
        }
        return example;
    }

    private static Schema<?> problemDetailSchema() {
        Schema<?> fieldError = new ObjectSchema()
                .addProperty("field", new StringSchema().example("owner"))
                .addProperty("message", new StringSchema().example("não deve estar em branco"));

        // Sem exemplos aqui: cada resposta recebe o seu em example(...).
        return new ObjectSchema()
                .description("Erro no formato RFC 9457")
                .addProperty("type", new StringSchema().description("URI do tipo de erro"))
                .addProperty("title", new StringSchema().description("Resumo do tipo de erro"))
                .addProperty("status", new IntegerSchema().description("Código HTTP"))
                .addProperty("detail", new StringSchema().description("Explicação deste caso"))
                .addProperty("instance", new StringSchema().description("Caminho da requisição"))
                .addProperty("errors", new ArraySchema().items(fieldError)
                        .description("Presente só nos erros 400 de validação"));
    }
}
