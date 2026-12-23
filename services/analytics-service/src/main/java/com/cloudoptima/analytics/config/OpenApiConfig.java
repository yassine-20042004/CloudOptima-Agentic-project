package com.cloudoptima.analytics.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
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
                        .version("1.1.0")
                        .contact(new Contact().name("Salahedinne Manaa — Data/ML & FinOps"))
                        .description("EF-ANA: Détection d'anomalies (Isolation Forest + VAE, CA-03 > 90%), "
                                + "prévision 24h (GBM-LSTM avec backtesting walk-forward, CA-04 MAPE <= 15%), "
                                + "détection des 4 catégories d'orphelins (EF-ANA-03), "
                                + "waste score par ressource et par équipe (EF-ANA-10 / CA-05) "
                                + "et recommandations de rightsizing (EF-ANA-05)."));
    }
}
