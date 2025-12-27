package com.urza.catalog.converter;

import com.urza.common.enums.base.ScryfallEnum;
import jakarta.persistence.AttributeConverter;

/**
 * Base converter for ScryfallEnum types to PostgreSQL enum values (lowercase).
 * All enum converters should extend this class.
 */
public abstract class PostgresEnumConverter<E extends Enum<E> & ScryfallEnum>
        implements AttributeConverter<E, String> {

    private final Class<E> enumClass;
    private final E unknownValue;

    protected PostgresEnumConverter(Class<E> enumClass) {
        this.enumClass = enumClass;
        try {
            this.unknownValue = Enum.valueOf(enumClass, "UNKNOWN");
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(
                "Enum " + enumClass.getSimpleName() + " must have an UNKNOWN constant", e);
        }
    }

    @Override
    public String convertToDatabaseColumn(E attribute) {
        if (attribute == null) {
            return null;
        }
        return attribute.name().toLowerCase();
    }

    @Override
    public E convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return unknownValue;
        }
        try {
            return Enum.valueOf(enumClass, dbData.toUpperCase());
        } catch (IllegalArgumentException e) {
            return unknownValue;
        }
    }
}
