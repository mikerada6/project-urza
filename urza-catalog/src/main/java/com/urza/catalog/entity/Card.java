package com.urza.catalog.entity;

import com.urza.common.enums.card.CardCategory;
import com.urza.common.enums.card.Color;
import com.urza.common.enums.card.Layout;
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
@Table(name = "cards")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Card {

    @Id
    @Column(name = "oracle_id", columnDefinition = "UUID")
    private UUID oracleId;

    @Column(name = "name", nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "layout", nullable = false, columnDefinition = "mtg_layout")
    private Layout layout;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, columnDefinition = "mtg_category")
    private CardCategory category;

    @Column(name = "mana_value")
    private Double manaValue;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "color_identity", columnDefinition = "TEXT[]")
    @Builder.Default
    private String[] colorIdentity = new String[0];

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "color_indicator", columnDefinition = "TEXT[]")
    @Builder.Default
    private String[] colorIndicator = new String[0];

    @Column(name = "is_reserved")
    private Boolean isReserved;

    @Column(name = "color_sort_order", nullable = false)
    private Integer colorSortOrder;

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

    @OneToMany(mappedBy = "card", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<CardFace> faces = new ArrayList<>();

    @OneToMany(mappedBy = "card", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<CardLegality> legalities = new ArrayList<>();
}
