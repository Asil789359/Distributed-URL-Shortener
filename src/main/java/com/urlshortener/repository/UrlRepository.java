package com.urlshortener.repository;

import com.urlshortener.domain.entity.Url;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.Optional;

@Repository
public interface UrlRepository extends JpaRepository<Url, Long> {

    Optional<Url> findByShortCode(String shortCode);

    Optional<Url> findByCustomAlias(String customAlias);

    @Query("SELECT u FROM Url u WHERE u.userId = :userId ORDER BY u.createdAt DESC")
    Page<Url> findByUserId(@Param("userId") Long userId, Pageable pageable);

    @Query("SELECT u FROM Url u WHERE u.isActive = true AND (u.expiresAt IS NULL OR u.expiresAt > :now)")
    Page<Url> findAllActive(@Param("now") LocalDateTime now, Pageable pageable);

    @Query("SELECT COUNT(u) FROM Url u WHERE u.createdAt >= :startTime AND u.createdAt < :endTime")
    long countCreatedBetween(@Param("startTime") LocalDateTime startTime, @Param("endTime") LocalDateTime endTime);

    @Query("SELECT u FROM Url u WHERE u.isActive = false OR (u.expiresAt IS NOT NULL AND u.expiresAt < :now)")
    Page<Url> findExpiredUrls(@Param("now") LocalDateTime now, Pageable pageable);

    boolean existsByShortCode(String shortCode);

    boolean existsByCustomAlias(String customAlias);
}
