package com.urza.catalog.repository;

import com.urza.catalog.entity.MagicSet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface MagicSetRepository extends JpaRepository<MagicSet, UUID> {

    Optional<MagicSet> findByCode(String code);

    Optional<MagicSet> findByCodeIgnoreCase(String code);

    @Query("SELECT s.contentHash FROM MagicSet s WHERE s.code = :code")
    Optional<String> findContentHashByCode(@Param("code") String code);

    @Query("SELECT s.name FROM MagicSet s WHERE s.code = :code")
    Optional<String> findNameByCode(@Param("code") String code);

    boolean existsByCode(String code);
}
