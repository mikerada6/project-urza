package com.urza.catalog.repository;

import com.urza.catalog.entity.CardImage;
import com.urza.common.enums.printing.ImageFormat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CardImageRepository extends JpaRepository<CardImage, Long>, JpaSpecificationExecutor<CardImage> {

    /**
     * Find image by printing ID, face index, and image type.
     * This is the primary lookup for the image API.
     */
    @Query("SELECT ci FROM CardImage ci WHERE ci.cardPrinting.id = :printingId " +
           "AND ci.faceIndex = :faceIndex AND ci.imageType = :imageType")
    Optional<CardImage> findByPrintingIdAndFaceIndexAndImageType(
            @Param("printingId") UUID printingId,
            @Param("faceIndex") Integer faceIndex,
            @Param("imageType") ImageFormat imageType
    );
}
