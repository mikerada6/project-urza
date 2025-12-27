package com.urza.catalog.converter;

import com.urza.common.enums.printing.ImageStatus;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class ImageStatusConverter extends PostgresEnumConverter<ImageStatus> {
    public ImageStatusConverter() {
        super(ImageStatus.class);
    }
}
