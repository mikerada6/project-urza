package com.urza.catalog.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "card_faces")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CardFace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "oracle_id", nullable = false)
    private Card card;

    @Column(name = "face_index", nullable = false)
    private Integer faceIndex;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "mana_cost", length = 100)
    private String manaCost;

    @Column(name = "type_line")
    private String typeLine;

    @Column(name = "oracle_text", columnDefinition = "TEXT")
    private String oracleText;

    @Column(name = "power", length = 10)
    private String power;

    @Column(name = "toughness", length = 10)
    private String toughness;

    @Column(name = "loyalty", length = 10)
    private String loyalty;

    @Column(name = "defense", length = 10)
    private String defense;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "colors", columnDefinition = "TEXT[]")
    @Builder.Default
    private String[] colors = new String[0];

    @Column(name = "keywords", columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> keywords = new ArrayList<>();

    @Column(name = "supertypes", columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> supertypes = new ArrayList<>();

    @Column(name = "types", columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> types = new ArrayList<>();

    @Column(name = "subtypes", columnDefinition = "TEXT[]")
    @Builder.Default
    private List<String> subtypes = new ArrayList<>();
}
