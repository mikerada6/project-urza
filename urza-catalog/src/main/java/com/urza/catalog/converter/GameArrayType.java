package com.urza.catalog.converter;

import com.urza.common.enums.system.Game;

/**
 * Hibernate UserType for PostgreSQL mtg_game[] arrays.
 */
public class GameArrayType extends PostgresEnumArrayType<Game> {
    public GameArrayType() {
        super(Game.class, "mtg_game");
    }
}
