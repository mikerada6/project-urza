package com.urza.catalog.converter;

import com.urza.common.enums.printing.Finish;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class FinishConverter extends PostgresEnumConverter<Finish> {
    public FinishConverter() {
        super(Finish.class);
    }
}
