package com.urza.catalog.converter;

import com.urza.common.enums.card.Color;

/**
 * Hibernate UserType for PostgreSQL mtg_color[] arrays.
 */
public class ColorArrayType extends PostgresEnumArrayType<Color> {
    public ColorArrayType() {
        super(Color.class, "mtg_color");
    }
}
