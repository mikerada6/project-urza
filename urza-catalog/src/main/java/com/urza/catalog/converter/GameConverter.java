package com.urza.catalog.converter;

import com.urza.common.enums.system.Game;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class GameConverter extends PostgresEnumConverter<Game> {
    public GameConverter() {
        super(Game.class);
    }
}
