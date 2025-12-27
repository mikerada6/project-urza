package com.urza.catalog.entity;

import com.urza.common.enums.system.SetType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "magic_sets")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MagicSet {

    @Id
    @Column(name = "id", columnDefinition = "UUID")
    private UUID id;

    @Column(name = "code", nullable = false, unique = true, length = 20)
    private String code;

    @Column(name = "mtgo_code", length = 20)
    private String mtgoCode;

    @Column(name = "arena_code", length = 20)
    private String arenaCode;

    @Column(name = "tcgplayer_id")
    private Integer tcgplayerId;

    @Column(name = "name", nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "set_type", nullable = false, columnDefinition = "mtg_set_type")
    private SetType setType;

    @Column(name = "released_at")
    private LocalDate releasedAt;

    @Column(name = "block_code", length = 20)
    private String blockCode;

    @Column(name = "block_name")
    private String blockName;

    @Column(name = "parent_set_code", length = 20)
    private String parentSetCode;

    @Column(name = "card_count")
    private Integer cardCount;

    @Column(name = "printed_size")
    private Integer printedSize;

    @Column(name = "is_digital")
    private Boolean isDigital;

    @Column(name = "is_foil_only")
    private Boolean isFoilOnly;

    @Column(name = "is_nonfoil_only")
    private Boolean isNonfoilOnly;

    @Column(name = "scryfall_uri", columnDefinition = "TEXT")
    private String scryfallUri;

    @Column(name = "api_uri", columnDefinition = "TEXT")
    private String apiUri;

    @Column(name = "icon_svg_uri", columnDefinition = "TEXT")
    private String iconSvgUri;

    @Column(name = "search_uri", columnDefinition = "TEXT")
    private String searchUri;

    @Column(name = "content_hash", length = 64)
    private String contentHash;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
