package com.urza.catalog.service;

import com.urza.catalog.dto.MagicSetDto;
import com.urza.catalog.entity.MagicSet;
import com.urza.catalog.repository.MagicSetRepository;
import com.urza.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service for Magic set operations.
 * Handles set retrieval, browsing, and search functionality.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MagicSetService {

    private final MagicSetRepository magicSetRepository;

    /**
     * Get all Magic sets with pagination and sorting.
     *
     * @param pageable Pagination and sorting parameters
     * @return Page of MagicSetDto
     */
    @Transactional(readOnly = true)
    public Page<MagicSetDto> getAllSets(Pageable pageable) {
        log.debug("Fetching all sets: page={}, size={}", pageable.getPageNumber(), pageable.getPageSize());

        Page<MagicSet> sets = magicSetRepository.findAll(pageable);

        Page<MagicSetDto> results = sets.map(this::mapToDto);

        log.info("Sets fetched: page_results={}, total={}, pages={}",
                results.getNumberOfElements(), results.getTotalElements(), results.getTotalPages());

        return results;
    }

    /**
     * Get a specific Magic set by set code.
     *
     * @param setCode The set code (case-insensitive)
     * @return MagicSetDto
     * @throws ResourceNotFoundException if set is not found
     */
    @Transactional(readOnly = true)
    public MagicSetDto getSetByCode(String setCode) {
        log.debug("Fetching set by code: setCode={}", setCode);

        MagicSet set = magicSetRepository.findByCodeIgnoreCase(setCode)
                .orElseThrow(() -> {
                    log.warn("Set not found: setCode={}", setCode);
                    return new ResourceNotFoundException(
                            String.format("Set not found with code: %s", setCode)
                    );
                });

        MagicSetDto result = mapToDto(set);

        log.info("Set found: code={}, name={}", result.getCode(), result.getName());

        return result;
    }

    /**
     * Map MagicSet entity to DTO.
     */
    private MagicSetDto mapToDto(MagicSet set) {
        return MagicSetDto.builder()
                .id(set.getId())
                .code(set.getCode())
                .name(set.getName())
                .setType(set.getSetType() != null ? set.getSetType().name() : null)
                .releasedAt(set.getReleasedAt())
                .parentSetCode(set.getParentSetCode())
                .cardCount(set.getCardCount())
                .printedSize(set.getPrintedSize())
                .isDigital(set.getIsDigital())
                .isFoilOnly(set.getIsFoilOnly())
                .isNonfoilOnly(set.getIsNonfoilOnly())
                .iconSvgUrl("/api/sets/" + set.getCode() + "/symbol")
                .blockCode(set.getBlockCode())
                .blockName(set.getBlockName())
                .build();
    }
}
