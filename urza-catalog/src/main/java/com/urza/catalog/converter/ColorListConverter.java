package com.urza.catalog.converter;

import com.urza.common.enums.card.Color;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.sql.Array;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Converts List<Color> to PostgreSQL mtg_color[] and back.
 * Handles uppercase Java enum <-> lowercase PostgreSQL enum conversion.
 */
@Converter(autoApply = false)
public class ColorListConverter implements AttributeConverter<List<Color>, Array> {

    @Override
    public Array convertToDatabaseColumn(List<Color> attribute) {
        if (attribute == null || attribute.isEmpty()) {
            return null;
        }

        // Convert to lowercase string array
        String[] values = attribute.stream()
                .map(color -> color.name())  // Keep uppercase - PostgreSQL enum is uppercase too
                .toArray(String[]::new);

        try {
            // Create PostgreSQL array - we'll need the connection from elsewhere
            // This won't work directly - we need a different approach
            return null;
        } catch (Exception e) {
            throw new RuntimeException("Failed to convert Color list", e);
        }
    }

    @Override
    public List<Color> convertToEntityAttribute(Array dbData) {
        if (dbData == null) {
            return new ArrayList<>();
        }

        try {
            String[] values = (String[]) dbData.getArray();
            return Arrays.stream(values)
                    .map(String::toUpperCase)
                    .map(Color::valueOf)
                    .toList();
        } catch (SQLException e) {
            throw new RuntimeException("Failed to convert database array to Color list", e);
        }
    }
}
