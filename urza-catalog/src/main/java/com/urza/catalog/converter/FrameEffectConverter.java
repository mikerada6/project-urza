package com.urza.catalog.converter;

import com.urza.common.enums.printing.FrameEffect;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class FrameEffectConverter extends PostgresEnumConverter<FrameEffect> {
    public FrameEffectConverter() {
        super(FrameEffect.class);
    }
}
