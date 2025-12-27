package com.urza.catalog.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Configuration for asynchronous task execution.
 * Enables @Async support for bulk download operations.
 */
@Configuration
@EnableAsync
public class AsyncConfig {
    // Spring Boot will auto-configure a task executor
}
