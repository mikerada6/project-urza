package com.urza.ingestor.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.urza.common.dto.SetMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Processes set JSON from Scryfall API and builds SetMessage.
 */
@Slf4j
@Service
public class SetProcessor {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    /**
     * Builds SetMessage from Scryfall set JSON.
     * @param setNode The Scryfall set JSON
     * @param jobId The ingestion job UUID for correlation
     */
    public SetMessage buildSetMessage(JsonNode setNode, String jobId) {
        return SetMessage.builder()
                // Observability metadata
                .jobId(jobId)
                .publishedAt(LocalDateTime.now())

                .id(getText(setNode, "id"))
                .code(getText(setNode, "code"))
                .mtgoCode(getText(setNode, "mtgo_code"))
                .arenaCode(getText(setNode, "arena_code"))
                .tcgplayerId(getInteger(setNode, "tcgplayer_id"))
                .name(getText(setNode, "name"))
                .setType(getText(setNode, "set_type"))
                .releasedAt(getDate(setNode, "released_at"))
                .blockCode(getText(setNode, "block_code"))
                .blockName(getText(setNode, "block"))
                .parentSetCode(getText(setNode, "parent_set_code"))
                .cardCount(getInteger(setNode, "card_count"))
                .printedSize(getInteger(setNode, "printed_size"))
                .digital(getBoolean(setNode, "digital"))
                .foilOnly(getBoolean(setNode, "foil_only"))
                .nonfoilOnly(getBoolean(setNode, "nonfoil_only"))
                .scryfallUri(getText(setNode, "scryfall_uri"))
                .uri(getText(setNode, "uri"))
                .iconSvgUri(getText(setNode, "icon_svg_uri"))
                .searchUri(getText(setNode, "search_uri"))
                .build();
    }

    private String getText(JsonNode node, String fieldName) {
        JsonNode field = node.path(fieldName);
        return (field.isMissingNode() || field.isNull()) ? null : field.asText();
    }

    private Integer getInteger(JsonNode node, String fieldName) {
        JsonNode field = node.path(fieldName);
        return (field.isMissingNode() || field.isNull()) ? null : field.asInt();
    }

    private Boolean getBoolean(JsonNode node, String fieldName) {
        JsonNode field = node.path(fieldName);
        return (field.isMissingNode() || field.isNull()) ? null : field.asBoolean();
    }

    private LocalDate getDate(JsonNode node, String fieldName) {
        JsonNode field = node.path(fieldName);
        if (field.isMissingNode() || field.isNull()) {
            return null;
        }

        try {
            return LocalDate.parse(field.asText(), DATE_FORMATTER);
        } catch (Exception e) {
            log.warn("Failed to parse date for field {}: {}", fieldName, field.asText());
            return null;
        }
    }
}
