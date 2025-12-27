package com.urza.gateway.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Health check endpoint that verifies connectivity to all downstream services.
 */
@Slf4j
@RestController
@RequestMapping("/health")
@RequiredArgsConstructor
public class HealthController {

    private final WebClient.Builder webClientBuilder;

    @GetMapping("/services")
    public Mono<Map<String, Object>> checkAllServices() {
        log.info("Checking health of all downstream services");

        Mono<ServiceHealth> ingestor = checkService("Ingestor", "http://localhost:8084/actuator/health");
        Mono<ServiceHealth> catalog = checkService("Catalog", "http://localhost:8081/actuator/health");
        Mono<ServiceHealth> market = checkService("Market", "http://localhost:8082/actuator/health");

        return Mono.zip(ingestor, catalog, market)
                .map(tuple -> {
                    Map<String, Object> response = new HashMap<>();
                    response.put("gateway", "UP");
                    response.put("services", Map.of(
                            "ingestor", tuple.getT1(),
                            "catalog", tuple.getT2(),
                            "market", tuple.getT3()
                    ));

                    boolean allUp = tuple.getT1().isUp() && tuple.getT2().isUp() && tuple.getT3().isUp();
                    response.put("overallStatus", allUp ? "HEALTHY" : "DEGRADED");

                    return response;
                });
    }

    private Mono<ServiceHealth> checkService(String name, String url) {
        return webClientBuilder.build()
                .get()
                .uri(url)
                .retrieve()
                .onStatus(status -> status.isError(), response ->
                        Mono.just(new RuntimeException("Service returned error status")))
                .bodyToMono(Map.class)
                .map(body -> new ServiceHealth(name, true, "UP"))
                .timeout(Duration.ofSeconds(2))
                .onErrorResume(error -> {
                    log.warn("Health check failed for {}: {}", name, error.getMessage());
                    return Mono.just(new ServiceHealth(name, false, "DOWN - " + error.getMessage()));
                });
    }

    private record ServiceHealth(String name, boolean up, String status) {
        public boolean isUp() {
            return up;
        }
    }
}
