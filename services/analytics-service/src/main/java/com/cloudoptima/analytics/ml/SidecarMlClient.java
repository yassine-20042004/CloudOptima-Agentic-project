package com.cloudoptima.analytics.ml;

import com.cloudoptima.analytics.dto.NormalizedCostEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Client optionnel vers le sidecar Python (scikit-learn / FastAPI) décrit dans la Table 7 du cahier des charges.
 * En cas d'indisponibilité ou de désactivation, un fallback transparent vers les modèles Java natifs est appliqué (Table 11).
 */
@Slf4j
@Component
public class SidecarMlClient {

    private final boolean enabled;
    private final String baseUrl;
    private final RestClient restClient;

    public SidecarMlClient(
            @Value("${cloudoptima.ml.sidecar.enabled:false}") boolean enabled,
            @Value("${cloudoptima.ml.sidecar.url:http://localhost:8095}") String baseUrl,
            @Value("${cloudoptima.ml.sidecar.timeout-ms:800}") int timeoutMs) {
        this.enabled = enabled;
        this.baseUrl = baseUrl;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> scoreAnomaly(NormalizedCostEvent event) {
        if (!enabled) {
            return Optional.empty();
        }
        try {
            Map<String, Object> response = restClient.post()
                    .uri("/detect")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(event)
                    .retrieve()
                    .body(Map.class);
            return Optional.ofNullable(response);
        } catch (Exception ex) {
            log.debug("Python ML sidecar unavailable at {}, falling back to native Java IF/VAE engine: {}",
                    baseUrl, ex.getMessage());
            return Optional.empty();
        }
    }

    @SuppressWarnings("unchecked")
    public Optional<Map<String, Object>> forecast24h(String team, List<Double> history) {
        if (!enabled) {
            return Optional.empty();
        }
        try {
            Map<String, Object> payload = Map.of("team", team, "historicalDailyCosts", history);
            Map<String, Object> response = restClient.post()
                    .uri("/forecast")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(Map.class);
            return Optional.ofNullable(response);
        } catch (Exception ex) {
            log.debug("Python ML sidecar unavailable at {}, falling back to native Java GBM-LSTM engine: {}",
                    baseUrl, ex.getMessage());
            return Optional.empty();
        }
    }
}
