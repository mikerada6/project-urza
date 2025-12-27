package com.urza.market.config;

import com.urza.common.constants.RabbitConstants;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ configuration for Market service.
 * Listens for price.update from Ingestor and card.registered from Catalog.
 *
 * Batch Processing Configuration:
 * - Batch size: 500 messages per batch (configurable via property)
 * - Prefetch: Pre-fetch 500 messages from broker for efficient batching
 * - Concurrency: 2-4 concurrent consumers for parallel batch processing
 * - Reduces 300k+ individual transactions to ~600 batch transactions
 */
@Configuration
public class RabbitMQConfig {

    @Value("${urza.market.batch.size:500}")
    private int batchSize;

    @Value("${urza.market.batch.concurrency.initial:2}")
    private int initialConcurrency;

    @Value("${urza.market.batch.concurrency.max:4}")
    private int maxConcurrency;

    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * Customizes the auto-configured RabbitTemplate to inject trace context.
     * This is called by Spring Boot AFTER RabbitTemplate is auto-configured.
     * Used for future price alert and movers & shakers notifications to Collection service.
     */
    @Bean
    public org.springframework.boot.autoconfigure.amqp.RabbitTemplateCustomizer rabbitTemplateCustomizer(Tracer tracer) {
        return (rabbitTemplate) -> {
            // Set message converter
            rabbitTemplate.setMessageConverter(messageConverter());

            // Inject trace context before publishing
            rabbitTemplate.setBeforePublishPostProcessors(message -> {
                if (tracer.currentSpan() != null) {
                    String traceId = tracer.currentSpan().context().traceId();
                    String spanId = tracer.currentSpan().context().spanId();

                    // Inject B3 headers (Zipkin format)
                    message.getMessageProperties().setHeader("X-B3-TraceId", traceId);
                    message.getMessageProperties().setHeader("X-B3-SpanId", spanId);
                    message.getMessageProperties().setHeader("X-B3-Sampled", "1");

                    // Also inject W3C Trace Context (for compatibility)
                    String traceparent = String.format("00-%s-%s-01", traceId, spanId);
                    message.getMessageProperties().setHeader("traceparent", traceparent);
                }
                return message;
            });
        };
    }

    /**
     * Default listener container factory that extracts trace context from incoming messages.
     * Used for non-batch listeners like card.registered.
     */
    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            brave.Tracer braveTracer) {

        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);

        // Set message converter
        factory.setMessageConverter(messageConverter());

        // Extract trace context from incoming message headers BEFORE processing
        factory.setAfterReceivePostProcessors(message -> {
            String traceId = (String) message.getMessageProperties().getHeader("X-B3-TraceId");
            String spanId = (String) message.getMessageProperties().getHeader("X-B3-SpanId");
            String sampled = (String) message.getMessageProperties().getHeader("X-B3-Sampled");

            if (traceId != null && spanId != null) {
                try {
                    // Parse hex strings to longs (handle 128-bit trace IDs)
                    long traceIdHigh = 0;
                    long traceIdLow;
                    if (traceId.length() > 16) {
                        traceIdHigh = Long.parseUnsignedLong(traceId.substring(0, traceId.length() - 16), 16);
                        traceIdLow = Long.parseUnsignedLong(traceId.substring(traceId.length() - 16), 16);
                    } else {
                        traceIdLow = Long.parseUnsignedLong(traceId, 16);
                    }
                    long spanIdLong = Long.parseUnsignedLong(spanId, 16);

                    // Build Brave TraceContext from extracted headers
                    brave.propagation.TraceContext context = brave.propagation.TraceContext.newBuilder()
                            .traceIdHigh(traceIdHigh)
                            .traceId(traceIdLow)
                            .spanId(spanIdLong)
                            .sampled("1".equals(sampled))
                            .build();

                    // Create child span, start it, and set it as current
                    brave.Span braveSpan = braveTracer.newChild(context);
                    braveSpan.start();
                    braveTracer.withSpanInScope(braveSpan);
                } catch (Exception e) {
                    // Log but don't fail message processing if trace propagation fails
                    System.err.println("Failed to propagate trace context: " + e.getMessage());
                }
            }

            return message;
        });

        return factory;
    }

    /**
     * Batch listener factory for high-volume price updates.
     * Processes messages in batches of 500 for optimal throughput.
     * Extracts trace context from the first message in each batch.
     */
    @Bean
    public SimpleRabbitListenerContainerFactory batchListenerFactory(
            ConnectionFactory connectionFactory,
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            brave.Tracer braveTracer) {

        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);

        // Enable batch processing
        factory.setBatchListener(true);
        factory.setConsumerBatchEnabled(true);
        factory.setBatchSize(batchSize);

        // Prefetch: fetch messages from broker in bulk
        factory.setPrefetchCount(batchSize);

        // Parallel batch processing with 2-4 concurrent consumers
        factory.setConcurrentConsumers(initialConcurrency);
        factory.setMaxConcurrentConsumers(maxConcurrency);

        // Use JSON converter
        factory.setMessageConverter(messageConverter());

        // Extract trace context from incoming message headers BEFORE processing
        factory.setAfterReceivePostProcessors(message -> {
            String traceId = (String) message.getMessageProperties().getHeader("X-B3-TraceId");
            String spanId = (String) message.getMessageProperties().getHeader("X-B3-SpanId");
            String sampled = (String) message.getMessageProperties().getHeader("X-B3-Sampled");

            if (traceId != null && spanId != null) {
                try {
                    // Parse hex strings to longs (handle 128-bit trace IDs)
                    long traceIdHigh = 0;
                    long traceIdLow;
                    if (traceId.length() > 16) {
                        traceIdHigh = Long.parseUnsignedLong(traceId.substring(0, traceId.length() - 16), 16);
                        traceIdLow = Long.parseUnsignedLong(traceId.substring(traceId.length() - 16), 16);
                    } else {
                        traceIdLow = Long.parseUnsignedLong(traceId, 16);
                    }
                    long spanIdLong = Long.parseUnsignedLong(spanId, 16);

                    // Build Brave TraceContext from extracted headers
                    brave.propagation.TraceContext context = brave.propagation.TraceContext.newBuilder()
                            .traceIdHigh(traceIdHigh)
                            .traceId(traceIdLow)
                            .spanId(spanIdLong)
                            .sampled("1".equals(sampled))
                            .build();

                    // Create child span, start it, and set it as current
                    brave.Span braveSpan = braveTracer.newChild(context);
                    braveSpan.start();
                    braveTracer.withSpanInScope(braveSpan);
                } catch (Exception e) {
                    // Log but don't fail message processing if trace propagation fails
                    System.err.println("Failed to propagate trace context: " + e.getMessage());
                }
            }

            return message;
        });

        return factory;
    }

    // Queue for receiving price.update messages from Ingestor
    @Bean
    public Queue priceUpdateQueue() {
        return new Queue(RabbitConstants.QUEUE_PRICE_UPDATE_MARKET, true);
    }

    @Bean
    public Binding priceUpdateBinding(@Qualifier("priceUpdateQueue") Queue priceUpdateQueue, @Qualifier("ingestExchange") TopicExchange ingestExchange) {
        return BindingBuilder
                .bind(priceUpdateQueue)
                .to(ingestExchange)
                .with(RabbitConstants.ROUTING_KEY_PRICE_UPDATE);
    }

    // Queue for receiving card.registered messages from Catalog
    @Bean
    public Queue cardRegisteredQueue() {
        return new Queue(RabbitConstants.QUEUE_CARD_REGISTERED_MARKET, true);
    }

    @Bean
    public Binding cardRegisteredBinding(@Qualifier("cardRegisteredQueue") Queue cardRegisteredQueue, @Qualifier("catalogExchange") TopicExchange catalogExchange) {
        return BindingBuilder
                .bind(cardRegisteredQueue)
                .to(catalogExchange)
                .with(RabbitConstants.ROUTING_KEY_CARD_REGISTERED);
    }
}
