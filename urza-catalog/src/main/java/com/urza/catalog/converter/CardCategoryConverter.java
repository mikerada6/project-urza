package com.urza.catalog.converter;

import com.urza.common.enums.card.CardCategory;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class CardCategoryConverter extends PostgresEnumConverter<CardCategory> {
    public CardCategoryConverter() {
        super(CardCategory.class);
    }
}
