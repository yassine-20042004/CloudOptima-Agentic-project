package com.cloudoptima.agent.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI agentOrchestratorOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("CloudOptima Agentic FinOps Committee API")
                        .version("1.0.0")
                        .description("EF-AGC: Comité d'Agents IA (Télémétrie, Analyse, Exécution), Consensus, Politiques YAML, Dry-Run et Audit Immuable"));
    }
}
