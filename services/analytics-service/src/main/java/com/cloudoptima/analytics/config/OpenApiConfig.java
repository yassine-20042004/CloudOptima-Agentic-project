package com.cloudoptima.analytics.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI analyticsOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("CloudOptima Analytics & Forecasting Service API")
                        .version("1.0.0")
                        .description("EF-ANA: Détection d'anomalies (Isolation Forest / VAE), prévision 24h (GBM-LSTM), ressources orphelines et rightsizing"));
    }
}
