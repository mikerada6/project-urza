package com.urza.common.http;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Centralized HTTP client for all Scryfall requests.
 * Enforces dual rate limiting to respect Scryfall's different limits:
 *
 * - API calls (api.scryfall.com): 50-100ms between requests (~10 requests/second)
 * - Image CDN (*.scryfall.io): Relaxed limits, we use 25ms (~40 requests/second)
 *
 * Thread-safe for concurrent use across multiple services.
 * Maintains separate rate limits for API vs CDN to maximize efficiency.
 */
@Slf4j
@Service
public class ScryfallHttpClient {

    private final HttpClient httpClient;
    private final AtomicLong lastApiRequestTimeMs = new AtomicLong(0);
    private final AtomicLong lastImageRequestTimeMs = new AtomicLong(0);
    private final AtomicLong cooldownUntilMs = new AtomicLong(0);
    private final long apiDelayMs;
    private final long imageDelayMs;
    private final long cooldownDurationMs;
    private final MeterRegistry meterRegistry;

    public ScryfallHttpClient(
            @Value("${urza.scryfall.api-rate-limit-ms:100}") long apiDelayMs,
            @Value("${urza.scryfall.image-rate-limit-ms:25}") long imageDelayMs,
            @Value("${urza.scryfall.cooldown-duration-ms:10000}") long cooldownDurationMs,
            MeterRegistry meterRegistry
    ) {
        this.apiDelayMs = apiDelayMs;
        this.imageDelayMs = imageDelayMs;
        this.cooldownDurationMs = cooldownDurationMs;
        this.meterRegistry = meterRegistry;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        log.info("ScryfallHttpClient initialized - API: {}ms/request, Images: {}ms/request, Cooldown: {}ms",
                apiDelayMs, imageDelayMs, cooldownDurationMs);
    }

    /**
     * Executes an HTTP request with automatic rate limiting.
     * Detects whether request is to API or image CDN and applies appropriate rate limit.
     * Also enforces global cooldown if any service has been rate limited.
     * Handles HTTP/2 GOAWAY frames with automatic retry.
     *
     * @param request The HTTP request to execute
     * @param bodyHandler Handler for the response body
     * @param <T> Response body type
     * @return HTTP response
     * @throws IOException If request fails after retry
     * @throws InterruptedException If rate limiting is interrupted
     */
    public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> bodyHandler)
            throws IOException, InterruptedException {

        // Check global cooldown first (applies to all services)
        checkGlobalCooldown();

        boolean isImageRequest = isImageRequest(request);
        String requestType = isImageRequest ? "image" : "api";
        applyRateLimit(isImageRequest);

        log.debug("Executing Scryfall {} request: {}",
                requestType, request.uri());

        Timer.Sample sample = Timer.start(meterRegistry);

        try {
            // Track request attempt
            meterRegistry.counter("urza.scryfall.http.requests.total",
                    "type", requestType).increment();

            HttpResponse<T> response = httpClient.send(request, bodyHandler);

            // Record response metrics
            meterRegistry.counter("urza.scryfall.http.responses.total",
                    "type", requestType,
                    "status", String.valueOf(response.statusCode())).increment();

            sample.stop(Timer.builder("urza.scryfall.http.duration")
                    .tag("type", requestType)
                    .tag("status", String.valueOf(response.statusCode()))
                    .register(meterRegistry));

            // If rate limited, trigger global cooldown for ALL services
            if (response.statusCode() == 429) {
                meterRegistry.counter("urza.scryfall.http.rate_limited.total",
                        "type", requestType).increment();
                triggerCooldown(isImageRequest);
            }

            return response;

        } catch (IOException e) {
            // Handle HTTP/2 GOAWAY - server is closing connection gracefully
            if (e.getMessage() != null && e.getMessage().contains("GOAWAY received")) {
                log.warn("GOAWAY received from Scryfall - server closing connection. Retrying with new connection...");

                // Record GOAWAY event
                meterRegistry.counter("urza.scryfall.http.goaway.total",
                        "type", requestType).increment();

                sample.stop(Timer.builder("urza.scryfall.http.duration")
                        .tag("type", requestType)
                        .tag("status", "goaway")
                        .register(meterRegistry));

                // Small backoff to let server recover
                Thread.sleep(1000);

                // Retry - HttpClient will create new connection
                Timer.Sample retrySample = Timer.start(meterRegistry);
                meterRegistry.counter("urza.scryfall.http.requests.total",
                        "type", requestType).increment();

                HttpResponse<T> response = httpClient.send(request, bodyHandler);

                meterRegistry.counter("urza.scryfall.http.responses.total",
                        "type", requestType,
                        "status", String.valueOf(response.statusCode())).increment();

                retrySample.stop(Timer.builder("urza.scryfall.http.duration")
                        .tag("type", requestType)
                        .tag("status", String.valueOf(response.statusCode()))
                        .register(meterRegistry));

                if (response.statusCode() == 429) {
                    meterRegistry.counter("urza.scryfall.http.rate_limited.total",
                            "type", requestType).increment();
                    triggerCooldown(isImageRequest);
                }

                return response;
            }

            // Record error
            meterRegistry.counter("urza.scryfall.http.errors.total",
                    "type", requestType,
                    "error", e.getClass().getSimpleName()).increment();

            sample.stop(Timer.builder("urza.scryfall.http.duration")
                    .tag("type", requestType)
                    .tag("status", "error")
                    .register(meterRegistry));

            // Re-throw other IOExceptions
            throw e;
        }
    }

    /**
     * Checks if we're in a global cooldown period and waits if necessary.
     * This affects ALL services to prevent cascading rate limit violations.
     */
    private void checkGlobalCooldown() throws InterruptedException {
        long cooldownUntil = cooldownUntilMs.get();
        long now = System.currentTimeMillis();

        if (now < cooldownUntil) {
            long waitTime = cooldownUntil - now;
            log.warn("Global cooldown active due to previous 429. Waiting {}ms before request.", waitTime);
            Thread.sleep(waitTime);
        }
    }

    /**
     * Triggers a global cooldown that affects all services.
     * Called when ANY service receives a 429 response.
     */
    private void triggerCooldown(boolean isImageRequest) {
        long cooldownUntil = System.currentTimeMillis() + cooldownDurationMs;
        cooldownUntilMs.set(cooldownUntil);

        log.error("RATE LIMITED (429) by Scryfall on {} request! " +
                        "Triggering {}ms global cooldown for ALL services. " +
                        "All requests will be paused until {}",
                isImageRequest ? "image" : "API",
                cooldownDurationMs,
                new java.util.Date(cooldownUntil));
    }

    /**
     * Determines if request is for an image (*.scryfall.io) vs API call (api.scryfall.com).
     */
    private boolean isImageRequest(HttpRequest request) {
        String host = request.uri().getHost();
        // Image CDN hosts: cards.scryfall.io, c1.scryfall.com, etc.
        return host != null && host.contains("scryfall.io");
    }

    /**
     * Applies appropriate rate limiting based on request type.
     * Thread-safe using synchronized block per request type.
     */
    private void applyRateLimit(boolean isImageRequest) throws InterruptedException {
        if (isImageRequest) {
            applyImageRateLimit();
        } else {
            applyApiRateLimit();
        }
    }

    /**
     * Rate limit for API calls (100ms default).
     */
    private synchronized void applyApiRateLimit() throws InterruptedException {
        long now = System.currentTimeMillis();
        long timeSinceLastRequest = now - lastApiRequestTimeMs.get();
        long remainingDelay = apiDelayMs - timeSinceLastRequest;

        if (remainingDelay > 0) {
            log.debug("API rate limiting: waiting {}ms", remainingDelay);
            Thread.sleep(remainingDelay);
        }

        lastApiRequestTimeMs.set(System.currentTimeMillis());
    }

    /**
     * Rate limit for image downloads (25ms default).
     */
    private synchronized void applyImageRateLimit() throws InterruptedException {
        long now = System.currentTimeMillis();
        long timeSinceLastRequest = now - lastImageRequestTimeMs.get();
        long remainingDelay = imageDelayMs - timeSinceLastRequest;

        if (remainingDelay > 0) {
            log.debug("Image rate limiting: waiting {}ms", remainingDelay);
            Thread.sleep(remainingDelay);
        }

        lastImageRequestTimeMs.set(System.currentTimeMillis());
    }

    /**
     * Gets the configured API delay.
     */
    public long getApiDelayMs() {
        return apiDelayMs;
    }

    /**
     * Gets the configured image delay.
     */
    public long getImageDelayMs() {
        return imageDelayMs;
    }

    /**
     * Gets the minimum delay (for backwards compatibility).
     * Returns API delay as it's the more conservative limit.
     */
    public long getMinimumDelayMs() {
        return apiDelayMs;
    }
}
