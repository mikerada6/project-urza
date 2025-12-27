package com.urza.common.constants;

/**
 * Centralized constants for RabbitMQ exchanges, queues, and routing keys.
 * These are shared across all Urza microservices.
 */
public final class RabbitConstants {

    private RabbitConstants() {
        throw new UnsupportedOperationException("Utility class");
    }

    // Exchanges
    public static final String INGEST_EXCHANGE = "urza.ingest.exchange";
    public static final String CATALOG_EXCHANGE = "urza.catalog.exchange";
    public static final String IMAGE_EXCHANGE = "urza.image.exchange";
    public static final String VISION_EXCHANGE = "urza.vision.exchange";
    public static final String USER_EXCHANGE = "urza.user.exchange";

    // Routing Keys
    public static final String ROUTING_KEY_SET_FOUND = "set.found";
    public static final String ROUTING_KEY_SET_PROCESSED = "set.processed";
    public static final String ROUTING_KEY_CARD_FOUND = "card.found";
    public static final String ROUTING_KEY_PRICE_UPDATE = "price.update";
    public static final String ROUTING_KEY_CARD_REGISTERED = "card.registered";
    public static final String ROUTING_KEY_IMAGE_FOUND = "image.found";
    public static final String ROUTING_KEY_IMAGE_DOWNLOADED = "image.downloaded";
    public static final String ROUTING_KEY_USER_DELETED = "user.deleted";

    // Queues - Catalog
    public static final String QUEUE_SET_FOUND_CATALOG = "catalog.set-found.queue";
    public static final String QUEUE_CARD_FOUND_CATALOG = "catalog.card-found.queue";

    // Queues - Ingestor
    public static final String QUEUE_SET_PROCESSED_INGESTOR = "ingestor.set-processed.queue";

    // Queues - Market
    public static final String QUEUE_PRICE_UPDATE_MARKET = "market.price-update.queue";
    public static final String QUEUE_PRICE_UPDATE_COLLECTION = "collection.price-update.queue";
    public static final String QUEUE_CARD_REGISTERED_MARKET = "market.card-registered.queue";
    public static final String QUEUE_CARD_REGISTERED_COLLECTION = "collection.card-registered.queue";
    public static final String QUEUE_IMAGE_FOUND_CATALOG = "catalog.image-found.queue";
    public static final String QUEUE_IMAGE_DOWNLOADED_VISION = "vision.image-downloaded.queue";
    public static final String QUEUE_USER_DELETED_COLLECTION = "collection.user-deleted.queue";
    public static final String QUEUE_USER_DELETED_MARKET = "market.user-deleted.queue";
}
