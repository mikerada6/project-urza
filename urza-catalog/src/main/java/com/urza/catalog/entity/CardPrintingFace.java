package com.urza.catalog.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Printing-specific face data that varies between printings.
 * Examples: flavor text, artist, illustration changes between printings.
 */
@Entity
@Table(name = "card_printing_faces")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CardPrintingFace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "card_printing_id", nullable = false)
    private CardPrinting cardPrinting;

    @Column(name = "face_index", nullable = false)
    private Integer faceIndex;

    @Column(name = "flavor_text", columnDefinition = "TEXT")
    private String flavorText;

    @Column(name = "watermark", length = 50)
    private String watermark;

    @Column(name = "artist")
    private String artist;

    @Column(name = "illustration_id", columnDefinition = "UUID")
    private UUID illustrationId;
}
