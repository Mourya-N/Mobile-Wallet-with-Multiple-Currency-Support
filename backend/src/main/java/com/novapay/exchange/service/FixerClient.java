package com.novapay.exchange.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

@Component
public class FixerClient {

    private static final Logger log = LoggerFactory.getLogger(FixerClient.class);

    private final String apiKey;
    private final RestClient restClient;

    public FixerClient(
            @Value("${novapay.integrations.fixer.api-key:}") String apiKey,
            @Value("${novapay.integrations.fixer.base-url:https://data.fixer.io/api}") String baseUrl) {
        this.apiKey = apiKey != null ? apiKey.trim() : "";
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    @SuppressWarnings("unchecked")
    public Optional<Map<String, BigDecimal>> fetchLatestRates(String symbolsCsv) {
        if (!isConfigured()) {
            return Optional.empty();
        }
        try {
            Map<String, Object> body = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/latest")
                            .queryParam("access_key", apiKey)
                            .queryParam("symbols", symbolsCsv)
                            .build())
                    .retrieve()
                    .body(Map.class);
            if (body != null && Boolean.TRUE.equals(body.get("success"))) {
                Map<String, Object> rawRates = (Map<String, Object>) body.get("rates");
                if (rawRates != null) {
                    Map<String, BigDecimal> parsed = new java.util.HashMap<>();
                    rawRates.forEach((k, v) -> parsed.put(k, new BigDecimal(v.toString())));
                    return Optional.of(parsed);
                }
            }
            log.warn("Fixer API returned unsuccessful response: {}", body);
            return Optional.empty();
        } catch (Exception e) {
            log.warn("Failed to fetch exchange rates from Fixer API: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
