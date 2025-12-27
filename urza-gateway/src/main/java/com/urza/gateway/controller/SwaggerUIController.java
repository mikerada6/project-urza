package com.urza.gateway.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Serves a standalone Swagger UI for the API Gateway.
 * This approach is more reliable than SpringDoc's auto-configuration for Spring Cloud Gateway.
 */
@RestController
public class SwaggerUIController {

    @GetMapping(value = "/swagger-ui.html", produces = MediaType.TEXT_HTML_VALUE)
    public Mono<String> swaggerUI() {
        return Mono.just("""
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>Urza API Gateway - Unified Swagger UI</title>
                    <link rel="stylesheet" type="text/css" href="https://cdnjs.cloudflare.com/ajax/libs/swagger-ui/5.17.14/swagger-ui.min.css">
                    <style>
                        body {
                            margin: 0;
                            padding: 0;
                        }
                        .swagger-ui .info .title {
                            font-size: 36px;
                        }
                        .topbar-wrapper img[alt="Swagger UI"] {
                            content: url('data:image/svg+xml,<svg xmlns="http://www.w3.org/2000/svg" width="150" height="40"><text x="10" y="30" font-family="Arial" font-size="24" fill="%23667eea">🎯 Urza Gateway</text></svg>');
                        }
                    </style>
                </head>
                <body>
                    <div id="swagger-ui"></div>

                    <script src="https://cdnjs.cloudflare.com/ajax/libs/swagger-ui/5.17.14/swagger-ui-bundle.min.js"></script>
                    <script src="https://cdnjs.cloudflare.com/ajax/libs/swagger-ui/5.17.14/swagger-ui-standalone-preset.min.js"></script>
                    <script>
                        window.onload = function() {
                            console.log('Initializing Swagger UI with multiple specs...');

                            const config = {
                                urls: [
                                    { url: "/v3/api-docs/market", name: "Market Service" },
                                    { url: "/v3/api-docs/catalog", name: "Catalog Service" },
                                    { url: "/v3/api-docs/ingestor", name: "Ingestor Service" }
                                ],
                                dom_id: '#swagger-ui',
                                deepLinking: true,
                                presets: [
                                    SwaggerUIBundle.presets.apis,
                                    SwaggerUIStandalonePreset
                                ],
                                plugins: [
                                    SwaggerUIBundle.plugins.DownloadUrl
                                ],
                                layout: "StandaloneLayout",
                                // Force all requests to go through the gateway
                                requestInterceptor: (req) => {
                                    // Ensure all API requests go through the gateway on port 8080
                                    const gatewayUrl = window.location.origin; // http://localhost:8080
                                    if (req.url.startsWith('http://localhost:808') || req.url.startsWith('http://localhost:8084')) {
                                        // Replace backend service URLs with gateway URL
                                        req.url = req.url.replace(/http:\\/\\/localhost:\\d+/, gatewayUrl);
                                    }
                                    console.log('Request URL:', req.url);
                                    return req;
                                },
                                // Modify OpenAPI specs to use gateway URL as server
                                responseInterceptor: (res) => {
                                    if (res.url.includes('/v3/api-docs/')) {
                                        try {
                                            const data = JSON.parse(res.text);
                                            if (data && data.servers) {
                                                // Replace all server URLs with gateway URL
                                                data.servers = [{ url: window.location.origin }];
                                                res.text = JSON.stringify(data);
                                            }
                                        } catch (e) {
                                            console.error('Error modifying OpenAPI spec:', e);
                                        }
                                    }
                                    return res;
                                }
                            };

                            console.log('Config:', config);

                            window.ui = SwaggerUIBundle(config);

                            console.log('Swagger UI initialized');
                        }
                    </script>
                </body>
                </html>
                """);
    }
}
