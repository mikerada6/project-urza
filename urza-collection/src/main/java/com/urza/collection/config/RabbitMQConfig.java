package com.urza.collection.config;

import com.urza.common.constants.RabbitConstants;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ configuration for Collection service.
 * Listens for:
 * - price.update from Ingestor (to update cached prices)
 * - card.registered from Catalog (to populate card registry)
 * - user.deleted from User (to clean up collections)
 */
@Configuration
public class RabbitMQConfig {

    @Bean
    public MessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    // Queue for receiving price.update messages
    @Bean
    public Queue priceUpdateQueue() {
        return new Queue(RabbitConstants.QUEUE_PRICE_UPDATE_COLLECTION, true);
    }

    @Bean
    public Binding priceUpdateBinding(@Qualifier("priceUpdateQueue") Queue priceUpdateQueue, @Qualifier("ingestExchange") TopicExchange ingestExchange) {
        return BindingBuilder
                .bind(priceUpdateQueue)
                .to(ingestExchange)
                .with(RabbitConstants.ROUTING_KEY_PRICE_UPDATE);
    }

    // Queue for receiving card.registered messages
    @Bean
    public Queue cardRegisteredQueue() {
        return new Queue(RabbitConstants.QUEUE_CARD_REGISTERED_COLLECTION, true);
    }

    @Bean
    public Binding cardRegisteredBinding(@Qualifier("cardRegisteredQueue") Queue cardRegisteredQueue, @Qualifier("catalogExchange") TopicExchange catalogExchange) {
        return BindingBuilder
                .bind(cardRegisteredQueue)
                .to(catalogExchange)
                .with(RabbitConstants.ROUTING_KEY_CARD_REGISTERED);
    }

    // Queue for receiving user.deleted messages
    @Bean
    public Queue userDeletedQueue() {
        return new Queue(RabbitConstants.QUEUE_USER_DELETED_COLLECTION, true);
    }

    @Bean
    public Binding userDeletedBinding(@Qualifier("userDeletedQueue") Queue userDeletedQueue, @Qualifier("userExchange") TopicExchange userExchange) {
        return BindingBuilder
                .bind(userDeletedQueue)
                .to(userExchange)
                .with(RabbitConstants.ROUTING_KEY_USER_DELETED);
    }
}
