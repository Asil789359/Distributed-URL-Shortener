package com.urlshortener.repository;

import com.urlshortener.domain.entity.AnalyticsEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AnalyticsEventRepository extends JpaRepository<AnalyticsEvent, Long> {

    @Query("SELECT a FROM AnalyticsEvent a WHERE a.shortCode = :shortCode ORDER BY a.eventTimestamp DESC")
    Page<AnalyticsEvent> findByShortCode(@Param("shortCode") String shortCode, Pageable pageable);

    @Query("SELECT COUNT(a) FROM AnalyticsEvent a WHERE a.shortCode = :shortCode")
    long countByShortCode(@Param("shortCode") String shortCode);

    @Query("SELECT COUNT(a) FROM AnalyticsEvent a WHERE a.shortCode = :shortCode AND a.eventTimestamp >= :startTime")
    long countByShortCodeSince(@Param("shortCode") String shortCode, @Param("startTime") LocalDateTime startTime);

    @Query("SELECT a FROM AnalyticsEvent a WHERE a.eventTimestamp >= :startTime AND a.eventTimestamp < :endTime ORDER BY a.eventTimestamp DESC")
    Page<AnalyticsEvent> findEventsBetween(@Param("startTime") LocalDateTime startTime, @Param("endTime") LocalDateTime endTime, Pageable pageable);

    @Query(value = "SELECT country, COUNT(*) as count FROM analytics_events WHERE short_code = :shortCode GROUP BY country ORDER BY count DESC", nativeQuery = true)
    List<Object[]> countClicksByCountry(@Param("shortCode") String shortCode);

    @Query(value = "SELECT device_type, COUNT(*) as count FROM analytics_events WHERE short_code = :shortCode GROUP BY device_type ORDER BY count DESC", nativeQuery = true)
    List<Object[]> countClicksByDevice(@Param("shortCode") String shortCode);

    @Query("DELETE FROM AnalyticsEvent a WHERE a.eventTimestamp < :cutoffDate")
    void deleteOlderThan(@Param("cutoffDate") LocalDateTime cutoffDate);
}
