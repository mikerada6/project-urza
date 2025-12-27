package com.urza.gateway.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Provides a unified landing page for accessing all service Swagger UIs.
 * Since Spring Cloud Gateway is a router, it doesn't have its own APIs to document.
 * Instead, we provide easy access to all downstream service Swagger UIs.
 */
@RestController
public class SwaggerAggregatorController {

    @GetMapping(value = {"/", "/swagger"}, produces = MediaType.TEXT_HTML_VALUE)
    public Mono<String> swaggerHome() {
        return Mono.just("""
                <!DOCTYPE html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1.0">
                    <title>Urza API Gateway - Service Documentation</title>
                    <style>
                        * {
                            margin: 0;
                            padding: 0;
                            box-sizing: border-box;
                        }
                        body {
                            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif;
                            background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
                            min-height: 100vh;
                            display: flex;
                            align-items: center;
                            justify-content: center;
                            padding: 20px;
                        }
                        .container {
                            background: white;
                            border-radius: 12px;
                            box-shadow: 0 20px 60px rgba(0,0,0,0.3);
                            max-width: 900px;
                            width: 100%;
                            padding: 40px;
                        }
                        h1 {
                            color: #2d3748;
                            font-size: 32px;
                            margin-bottom: 10px;
                            text-align: center;
                        }
                        .subtitle {
                            color: #718096;
                            text-align: center;
                            margin-bottom: 40px;
                            font-size: 16px;
                        }
                        .services {
                            display: grid;
                            gap: 20px;
                            margin-bottom: 30px;
                        }
                        .service-card {
                            border: 2px solid #e2e8f0;
                            border-radius: 8px;
                            padding: 24px;
                            transition: all 0.3s ease;
                            cursor: pointer;
                            text-decoration: none;
                            display: block;
                        }
                        .service-card:hover {
                            border-color: #667eea;
                            transform: translateY(-4px);
                            box-shadow: 0 8px 20px rgba(102, 126, 234, 0.2);
                        }
                        .service-name {
                            font-size: 20px;
                            font-weight: 600;
                            color: #2d3748;
                            margin-bottom: 8px;
                        }
                        .service-description {
                            color: #718096;
                            font-size: 14px;
                            margin-bottom: 12px;
                        }
                        .service-endpoints {
                            display: flex;
                            gap: 10px;
                            flex-wrap: wrap;
                        }
                        .endpoint-badge {
                            background: #edf2f7;
                            color: #4a5568;
                            padding: 4px 12px;
                            border-radius: 4px;
                            font-size: 12px;
                            font-family: 'Courier New', monospace;
                        }
                        .footer {
                            text-align: center;
                            color: #a0aec0;
                            font-size: 14px;
                            padding-top: 20px;
                            border-top: 1px solid #e2e8f0;
                        }
                        .status {
                            display: inline-block;
                            width: 8px;
                            height: 8px;
                            background: #48bb78;
                            border-radius: 50%;
                            margin-right: 8px;
                            animation: pulse 2s infinite;
                        }
                        @keyframes pulse {
                            0%, 100% { opacity: 1; }
                            50% { opacity: 0.5; }
                        }
                        .health-link {
                            display: inline-block;
                            margin-top: 20px;
                            padding: 10px 20px;
                            background: #edf2f7;
                            color: #4a5568;
                            text-decoration: none;
                            border-radius: 6px;
                            font-size: 14px;
                            transition: background 0.3s ease;
                        }
                        .health-link:hover {
                            background: #e2e8f0;
                        }
                    </style>
                </head>
                <body>
                    <div class="container">
                        <h1>🎯 Urza API Gateway</h1>
                        <p class="subtitle">
                            <span class="status"></span>
                            Gateway is running on port 8080
                        </p>

                        <div style="text-align: center; margin-bottom: 30px;">
                            <a href="/swagger-ui.html" style="display: inline-block; padding: 15px 30px; background: linear-gradient(135deg, #667eea 0%, #764ba2 100%); color: white; text-decoration: none; border-radius: 8px; font-size: 18px; font-weight: 600; box-shadow: 0 4px 12px rgba(102, 126, 234, 0.4); transition: transform 0.3s ease, box-shadow 0.3s ease;" onmouseover="this.style.transform='translateY(-2px)'; this.style.boxShadow='0 6px 16px rgba(102, 126, 234, 0.6)';" onmouseout="this.style.transform='translateY(0)'; this.style.boxShadow='0 4px 12px rgba(102, 126, 234, 0.4)';">
                                📚 Unified Swagger UI - All Services
                            </a>
                            <p style="margin-top: 10px; color: #718096; font-size: 14px;">Browse all API endpoints from all services in one place</p>
                        </div>

                        <div class="services">
                            <a href="http://localhost:8082/swagger-ui.html" target="_blank" class="service-card">
                                <div class="service-name">💰 Market Service</div>
                                <div class="service-description">Price tracking, market analysis, and financial data</div>
                                <div class="service-endpoints">
                                    <span class="endpoint-badge">/api/prices/**</span>
                                    <span class="endpoint-badge">/api/admin/**</span>
                                </div>
                            </a>

                            <a href="http://localhost:8081/swagger-ui.html" target="_blank" class="service-card">
                                <div class="service-name">📚 Catalog Service</div>
                                <div class="service-description">Card catalog, sets, images, and metadata</div>
                                <div class="service-endpoints">
                                    <span class="endpoint-badge">/api/cards/**</span>
                                    <span class="endpoint-badge">/api/sets/**</span>
                                    <span class="endpoint-badge">/api/images/**</span>
                                    <span class="endpoint-badge">/api/symbols/**</span>
                                </div>
                            </a>

                            <a href="http://localhost:8084/swagger-ui.html" target="_blank" class="service-card">
                                <div class="service-name">⚡ Ingestor Service</div>
                                <div class="service-description">Bulk data ingestion and job management</div>
                                <div class="service-endpoints">
                                    <span class="endpoint-badge">/api/ingestion/**</span>
                                </div>
                            </a>
                        </div>

                        <div class="footer">
                            <a href="/health/services" class="health-link">🏥 Check Service Health</a>
                            <p style="margin-top: 20px;">
                                Project Urza - Magic: The Gathering Asset Management
                            </p>
                        </div>
                    </div>
                </body>
                </html>
                """);
    }
}
