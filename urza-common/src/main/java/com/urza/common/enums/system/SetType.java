package com.urza.common.enums.system;

import com.urza.common.enums.base.ScryfallEnum;
import lombok.Getter;

@Getter
public enum SetType implements ScryfallEnum {
    CORE("Core", "Core set"),
    EXPANSION("Expansion", "Standard expansion set"),
    MASTERS("Masters", "Masters reprint set"),
    MASTERPIECE("Masterpiece", "Masterpiece series"),
    DRAFT_INNOVATION("Draft Innovation", "Innovative draft set"),
    COMMANDER("Commander", "Commander-focused set"),
    PROCON("Promo/Con", "Promo and convention sets"),
    DUEL_DECK("Duel Deck", "Duel Decks"),
    FROM_THE_VAULT("From the Vault", "From the Vault series"),
    PREMIUM_DECK("Premium Deck", "Premium Deck Series"),
    ARCHENEMY("Archenemy", "Archenemy set"),
    PLANECHASE("Planechase", "Planechase set"),
    CONSPIRACY("Conspiracy", "Conspiracy set"),
    VANGUARD("Vanguard", "Vanguard set"),
    FUNNY("Funny", "Un-set or humorous"),
    STARTER("Starter", "Starter/intro product"),
    BOX("Box", "Box set"),
    PROMO("Promo", "Promotional cards"),
    TOKEN("Token", "Token cards"),
    MEMORABILIA("Memorabilia", "Memorabilia items"),
    ALCHEMY("Alchemy", "Arena Alchemy set"),
    ARSENAL("Arsenal", "Historic Arsenal"),
    SPELLBOOK("Spellbook", "Signature Spellbook series"),
    TREASURE_CHEST("Treasure Chest", "MTGO Treasure Chest"),
    MINIGAME("Minigame", "Minigame promotional set"),
    ETERNAL("Eternal", "Eternal format focused set"),
    UNKNOWN("Unknown", "Unrecognized set type from Scryfall - requires code update");

    private final String displayName;
    private final String description;

    SetType(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }
}
