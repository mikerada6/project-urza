package com.urza.catalog.repository;

import com.urza.catalog.entity.CardImage;
import com.urza.common.enums.printing.ImageFormat;
import com.urza.common.enums.printing.ImageStatus;
import org.springframework.data.jpa.domain.Specification;

/**
 * Specifications for building dynamic CardImage queries.
 * Much cleaner than manual CriteriaBuilder usage.
 */
public class CardImageSpecifications {

    /**
     * Filter by image status.
     */
    public static Specification<CardImage> hasStatus(ImageStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    /**
     * Filter by image format/type.
     */
    public static Specification<CardImage> hasImageType(ImageFormat imageType) {
        return (root, query, cb) -> cb.equal(root.get("imageType"), imageType);
    }

    /**
     * Filter by set code (via CardPrinting).
     */
    public static Specification<CardImage> hasSetCode(String setCode) {
        return (root, query, cb) -> cb.equal(
                root.get("cardPrinting").get("setCode"),
                setCode.toLowerCase()
        );
    }

    /**
     * Only images with PENDING status (not yet downloaded).
     */
    public static Specification<CardImage> onlyPending() {
        return hasStatus(ImageStatus.PENDING);
    }

    /**
     * Images that need to be downloaded.
     * Only includes PENDING status.
     * MISSING status is reserved for 404s and images that truly don't exist.
     */
    public static Specification<CardImage> needsDownload() {
        return hasStatus(ImageStatus.PENDING);
    }
}
