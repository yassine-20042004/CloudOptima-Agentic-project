package com.cloudoptima.cost.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI costAllocationOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("CloudOptima Cost Allocation Service API")
                        .version("1.0.0")
                        .description("Moteur d'allocation des coûts, tagging intelligent, imputation métier et budgets"));
    }
}
