package com.cloudoptima.ingestion.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI ingestionOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("CloudOptima Ingestion Service API")
                        .version("1.0.0")
                        .description("EF-ING: Collecte multi-cloud (AWS/Azure), normalisation canonique, idempotence et publication Kafka/RabbitMQ"));
    }
}
