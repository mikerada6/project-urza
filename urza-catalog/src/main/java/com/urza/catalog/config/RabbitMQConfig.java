package com.urza.catalog.config;

import com.urza.common.constants.RabbitConstants;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.TraceContext;
import io.micrometer.tracing.Tracer;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ configuration for Catalog service.
 * Creates queues for receiving set.found and card.found messages.
 * Publishes set.processed events back to ingestor.
 * Configures trace propagation through message headers.
 */
@Configuration
public class RabbitMQConfig {

    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * Default listener container factory that extracts trace context from incoming messages.
     * This ensures distributed tracing works across RabbitMQ message boundaries.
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
     * Customizes the auto-configured RabbitTemplate to inject trace context.
     * This is called by Spring Boot AFTER RabbitTemplate is auto-configured.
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
     * RabbitAdmin bean for queue monitoring and management.
     */
    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        return new RabbitAdmin(connectionFactory);
    }

    // Queue for receiving set.found messages from Ingestor
    @Bean
    public Queue setFoundQueue() {
        return new Queue(RabbitConstants.QUEUE_SET_FOUND_CATALOG, true);
    }

    @Bean
    public Binding setFoundBinding(@Qualifier("setFoundQueue") Queue setFoundQueue, @Qualifier("ingestExchange") TopicExchange ingestExchange) {
        return BindingBuilder
                .bind(setFoundQueue)
                .to(ingestExchange)
                .with(RabbitConstants.ROUTING_KEY_SET_FOUND);
    }

    // Queue for receiving card.found messages from Ingestor
    @Bean
    public Queue cardFoundQueue() {
        return new Queue(RabbitConstants.QUEUE_CARD_FOUND_CATALOG, true);
    }

    @Bean
    public Binding cardFoundBinding(@Qualifier("cardFoundQueue") Queue cardFoundQueue, @Qualifier("ingestExchange") TopicExchange ingestExchange) {
        return BindingBuilder
                .bind(cardFoundQueue)
                .to(ingestExchange)
                .with(RabbitConstants.ROUTING_KEY_CARD_FOUND);
    }
}
