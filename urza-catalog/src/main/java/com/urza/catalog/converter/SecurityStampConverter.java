package com.urza.catalog.converter;

import com.urza.common.enums.card.SecurityStamp;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class SecurityStampConverter extends PostgresEnumConverter<SecurityStamp> {
    public SecurityStampConverter() {
        super(SecurityStamp.class);
    }
}
