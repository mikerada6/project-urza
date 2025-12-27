package com.urza.ingestor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Client for interacting with Scryfall API.
 */
@Slf4j
@Service
public class ScryfallApiClient {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final int rateLimitDelay;

    public ScryfallApiClient(
            WebClient.Builder webClientBuilder,
            ObjectMapper objectMapper,
            @Value("${scryfall.bulk-data-url:https://api.scryfall.com/bulk-data}") String baseUrl,
            @Value("${scryfall.rate-limit-delay-ms:100}") int rateLimitDelay,
            @Value("${scryfall.connect-timeout-ms:10000}") int connectTimeout,
            @Value("${scryfall.read-timeout-ms:30000}") int readTimeout) {

        // Configure increased buffer size for large Scryfall responses
        ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(configurer -> configurer
                        .defaultCodecs()
                        .maxInMemorySize(10 * 1024 * 1024)) // 10MB buffer
                .build();

        this.webClient = webClientBuilder
                .baseUrl(baseUrl)
                .exchangeStrategies(strategies)
                .build();

        this.objectMapper = objectMapper;
        this.rateLimitDelay = rateLimitDelay;

        log.info("Initialized Scryfall API client with base URL: {}", baseUrl);
    }

    /**
     * Fetches all sets from Scryfall API.
     *
     * @return List of Set JSON nodes
     */
    public List<JsonNode> fetchAllSets() {
        log.info("Fetching all sets from Scryfall API...");

        try {
            // Rate limit delay before API call
            Thread.sleep(rateLimitDelay);

            String response = webClient.get()
                    .uri("https://api.scryfall.com/sets")
                    .retrieve()
                    .bodyToMono(String.class)
                    .block(Duration.ofSeconds(30));

            if (response == null) {
                throw new RuntimeException("Empty response from Scryfall /sets endpoint");
            }

            JsonNode root = objectMapper.readTree(response);
            JsonNode dataNode = root.path("data");

            if (!dataNode.isArray()) {
                throw new RuntimeException("Expected 'data' array in /sets response");
            }

            List<JsonNode> sets = new ArrayList<>();
            for (JsonNode setNode : dataNode) {
                sets.add(setNode);
            }

            log.info("Fetched {} sets from Scryfall", sets.size());
            return sets;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted while fetching sets", e);
        } catch (Exception e) {
            log.error("Failed to fetch sets from Scryfall", e);
            throw new RuntimeException("Failed to fetch sets from Scryfall: " + e.getMessage(), e);
        }
    }
}
