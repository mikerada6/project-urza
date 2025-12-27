package com.urza.catalog.converter;

import com.urza.common.enums.printing.Frame;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class FrameConverter extends PostgresEnumConverter<Frame> {
    public FrameConverter() {
        super(Frame.class);
    }
}
