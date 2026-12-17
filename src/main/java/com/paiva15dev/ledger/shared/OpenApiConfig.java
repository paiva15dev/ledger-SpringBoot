package com.paiva15dev.ledger.shared;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Dados gerais que aparecem no topo do Swagger UI (/swagger-ui.html). */
@Configuration
public class OpenApiConfig {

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
}
