package com.urza.catalog.converter;

import com.urza.common.enums.printing.PromoType;

/**
 * Hibernate UserType for PostgreSQL mtg_promo_type[] arrays.
 */
public class PromoTypeArrayType extends PostgresEnumArrayType<PromoType> {
    public PromoTypeArrayType() {
        super(PromoType.class, "mtg_promo_type");
    }
}
