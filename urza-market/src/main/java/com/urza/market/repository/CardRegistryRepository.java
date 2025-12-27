package com.urza.market.repository;

import com.urza.market.entity.CardRegistry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface CardRegistryRepository extends JpaRepository<CardRegistry, UUID> {

    boolean existsByPrintingId(UUID printingId);
}
