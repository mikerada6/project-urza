package com.urza.catalog.converter;

import com.urza.common.enums.printing.FrameEffect;

/**
 * Hibernate UserType for PostgreSQL mtg_frame_effect[] arrays.
 */
public class FrameEffectArrayType extends PostgresEnumArrayType<FrameEffect> {
    public FrameEffectArrayType() {
        super(FrameEffect.class, "mtg_frame_effect");
    }
}
