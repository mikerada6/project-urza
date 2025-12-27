package com.urza.catalog.converter;

import com.urza.common.enums.card.Rarity;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class RarityConverter extends PostgresEnumConverter<Rarity> {
    public RarityConverter() {
        super(Rarity.class);
    }
}
