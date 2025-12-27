package com.urza.catalog.converter;

import com.urza.common.enums.printing.Finish;

/**
 * Hibernate UserType for PostgreSQL mtg_finish[] arrays.
 */
public class FinishArrayType extends PostgresEnumArrayType<Finish> {
    public FinishArrayType() {
        super(Finish.class, "mtg_finish");
    }
}
