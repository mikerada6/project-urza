package com.urza.catalog.converter;

import com.urza.common.enums.printing.ImageFormat;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class ImageFormatConverter extends PostgresEnumConverter<ImageFormat> {
    public ImageFormatConverter() {
        super(ImageFormat.class);
    }
}
