package com.urza.catalog.entity;

import com.urza.common.enums.mechanics.Legality;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "card_legality")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CardLegality {

    @EmbeddedId
    private CardLegalityId id;

    @ManyToOne(fetch = FetchType.LAZY)
    @MapsId("oracleId")
    @JoinColumn(name = "oracle_id", nullable = false)
    private Card card;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, columnDefinition = "mtg_legality")
    private Legality status;

    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CardLegalityId implements java.io.Serializable {
        @Column(name = "oracle_id", columnDefinition = "UUID")
        private java.util.UUID oracleId;

        @Column(name = "format", nullable = false, length = 50)
        private String format;
    }
}
