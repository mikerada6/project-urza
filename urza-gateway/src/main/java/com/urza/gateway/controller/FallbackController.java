package com.urza.gateway.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Fallback controller for circuit breaker errors.
 * Provides user-friendly error messages when downstream services are unavailable.
 */
@RestController
@RequestMapping("/fallback")
public class FallbackController {

    @GetMapping("/ingestor")
    public Mono<ResponseEntity<Map<String, Object>>> ingestorFallback() {
        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of(
                        "success", false,
                        "error", "Ingestor service is currently unavailable. Please try again later.",
                        "service", "urza-ingestor",
                        "timestamp", LocalDateTime.now()
                )));
    }

    @GetMapping("/catalog")
    public Mono<ResponseEntity<Map<String, Object>>> catalogFallback() {
        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of(
                        "success", false,
                        "error", "Catalog service is currently unavailable. Please try again later.",
                        "service", "urza-catalog",
                        "timestamp", LocalDateTime.now()
                )));
    }

    @GetMapping("/market")
    public Mono<ResponseEntity<Map<String, Object>>> marketFallback() {
        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of(
                        "success", false,
                        "error", "Market service is currently unavailable. Please try again later.",
                        "service", "urza-market",
                        "timestamp", LocalDateTime.now()
                )));
    }
}
