package com.urza.catalog.converter;

import com.urza.common.enums.system.SetType;
import jakarta.persistence.Converter;

/**
 * JPA converter for SetType enum to match PostgreSQL enum values (lowercase).
 */
@Converter(autoApply = true)
public class SetTypeConverter extends PostgresEnumConverter<SetType> {
    public SetTypeConverter() {
        super(SetType.class);
    }
}
