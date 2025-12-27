package com.urza.catalog.entity;

import com.urza.common.enums.card.Rarity;
import com.urza.common.enums.card.SecurityStamp;
import com.urza.common.enums.printing.*;
import com.urza.common.enums.system.Game;
import com.urza.common.enums.system.Language;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "card_printings")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CardPrinting {

    @Id
    @Column(name = "id", columnDefinition = "UUID")
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "oracle_id", nullable = false)
    private Card card;

    @Column(name = "set_code", nullable = false, length = 20)
    private String setCode;

    @Column(name = "collector_number", nullable = false, length = 30)
    private String collectorNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "rarity", nullable = false, columnDefinition = "mtg_rarity")
    private Rarity rarity;

    @Column(name = "flavor_name")
    private String flavorName;

    @Enumerated(EnumType.STRING)
    @Column(name = "lang", nullable = false, columnDefinition = "mtg_language")
    private Language lang;

    @Enumerated(EnumType.STRING)
    @Column(name = "border_color", nullable = false, columnDefinition = "mtg_border_color")
    private BorderColor borderColor;

    @Enumerated(EnumType.STRING)
    @Column(name = "frame", nullable = false, columnDefinition = "mtg_frame")
    private Frame frame;

    @Enumerated(EnumType.STRING)
    @Column(name = "security_stamp", columnDefinition = "mtg_security_stamp")
    private SecurityStamp securityStamp;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "finishes", columnDefinition = "TEXT[]")
    @Builder.Default
    private String[] finishes = new String[0];

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "games", columnDefinition = "TEXT[]")
    @Builder.Default
    private String[] games = new String[0];

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "promo_types", columnDefinition = "TEXT[]")
    @Builder.Default
    private String[] promoTypes = new String[0];

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "frame_effects", columnDefinition = "TEXT[]")
    @Builder.Default
    private String[] frameEffects = new String[0];

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "attraction_lights", columnDefinition = "INTEGER[]")
    @Builder.Default
    private Integer[] attractionLights = new Integer[0];

    @Column(name = "variation_of", columnDefinition = "UUID")
    private UUID variationOf;

    @Column(name = "is_full_art")
    private Boolean isFullArt;

    @Column(name = "is_textless")
    private Boolean isTextless;

    @Column(name = "is_promo")
    private Boolean isPromo;

    @Column(name = "is_reprint")
    private Boolean isReprint;

    @Column(name = "is_oversized")
    private Boolean isOversized;

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @Column(name = "data_timestamp")
    private LocalDateTime dataTimestamp;  // When source file was generated (from filename)

    @Column(name = "scryfall_updated_at")
    private LocalDateTime scryfallUpdatedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "cardPrinting", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<CardImage> images = new ArrayList<>();

    @OneToMany(mappedBy = "cardPrinting", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<CardPrintingFace> printingFaces = new ArrayList<>();
}
