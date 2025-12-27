package com.urza.common.config;

import com.urza.common.constants.RabbitConstants;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Shared RabbitMQ configuration for all Urza microservices.
 * Auto-creates Topic Exchanges for event-driven communication.
 */
@Configuration
public class UrzaRabbitConfig {

    /**
     * JSON message converter for automatic serialization/deserialization of DTOs.
     */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public TopicExchange ingestExchange() {
        return new TopicExchange(RabbitConstants.INGEST_EXCHANGE);
    }

    @Bean
    public TopicExchange catalogExchange() {
        return new TopicExchange(RabbitConstants.CATALOG_EXCHANGE);
    }

    @Bean
    public TopicExchange imageExchange() {
        return new TopicExchange(RabbitConstants.IMAGE_EXCHANGE);
    }

    @Bean
    public TopicExchange visionExchange() {
        return new TopicExchange(RabbitConstants.VISION_EXCHANGE);
    }

    @Bean
    public TopicExchange userExchange() {
        return new TopicExchange(RabbitConstants.USER_EXCHANGE);
    }
}
