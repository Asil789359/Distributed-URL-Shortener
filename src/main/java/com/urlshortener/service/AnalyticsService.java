package com.urlshortener.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.urlshortener.domain.dto.ClickEvent;
import com.urlshortener.domain.entity.AnalyticsEvent;
import com.urlshortener.repository.AnalyticsEventRepository;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@Transactional
public class AnalyticsService {

    @Autowired
    private AnalyticsEventRepository analyticsEventRepository;

    @Autowired
    private RedisTemplate<String, Long> redisTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private static final String ANALYTICS_CACHE_PREFIX = "analytics:";
    private static final String CLICKS_KEY = "clicks:";
    private static final String CACHE_HITS_KEY = "cache:hits:";
    private static final String CACHE_MISSES_KEY = "cache:misses:";

    /**
     * Consume click events from Kafka
     */
    @KafkaListener(topics = "url-click-events", groupId = "analytics-group")
    @Retry(name = "analyticsService")
    public void consumeClickEvent(String message) {
        try {
            ClickEvent event = objectMapper.readValue(message, ClickEvent.class);
            processClickEvent(event);
        } catch (Exception e) {
            log.error("Failed to process click event: {}", message, e);
        }
    }

    /**
     * Process click event and store analytics
     */
    private void processClickEvent(ClickEvent event) {
        String shortCode = event.getShortCode();

        // Increment click count in Redis (fast)
        incrementClickCount(shortCode);

        // Process cache hit/miss tracking
        if (event.getTimestamp() != null) {
            String cacheHitKey = CACHE_HITS_KEY + shortCode;
            String cacheMissKey = CACHE_MISSES_KEY + shortCode;
            // This would be set by URL service before publishing
        }

        // Store event in database (batch)
        AnalyticsEvent analyticsEvent = AnalyticsEvent.builder()
                .shortCode(shortCode)
                .eventTimestamp(LocalDateTime.now())
                .ipAddress(event.getIpAddress())
                .userAgent(event.getUserAgent())
                .referrer(event.getReferrer())
                .country(event.getCountry())
                .deviceType(event.getDeviceType())
                .build();

        analyticsEventRepository.save(analyticsEvent);
        log.debug("Stored analytics event for short code: {}", shortCode);
    }

    /**
     * Get total clicks for a short code
     */
    public long getTotalClicks(String shortCode) {
        try {
            String key = CLICKS_KEY + shortCode;
            Long count = redisTemplate.opsForValue().get(key);
            if (count != null) {
                return count;
            }
        } catch (Exception e) {
            log.debug("Failed to get redis click count", e);
        }

        // Fallback to database
        return analyticsEventRepository.countByShortCode(shortCode);
    }

    /**
     * Get clicks by country
     */
    public Map<String, Long> getClicksByCountry(String shortCode) {
        List<Object[]> results = analyticsEventRepository.countClicksByCountry(shortCode);
        return results.stream()
                .collect(Collectors.toMap(
                        row -> (String) row[0],
                        row -> ((Number) row[1]).longValue()
                ));
    }

    /**
     * Get clicks by device type
     */
    public Map<String, Long> getClicksByDevice(String shortCode) {
        List<Object[]> results = analyticsEventRepository.countClicksByDevice(shortCode);
        return results.stream()
                .collect(Collectors.toMap(
                        row -> (String) row[0],
                        row -> ((Number) row[1]).longValue()
                ));
    }

    /**
     * Get clicks aggregated by day
     */
    public Map<String, Long> getClicksByDay(String shortCode) {
        Map<String, Long> clicksByDay = new HashMap<>();
        List<AnalyticsEvent> events = analyticsEventRepository.findByShortCode(shortCode,
                org.springframework.data.domain.PageRequest.of(0, 10000)).getContent();

        events.forEach(event -> {
            LocalDate date = event.getEventTimestamp().toLocalDate();
            clicksByDay.put(date.toString(),
                    clicksByDay.getOrDefault(date.toString(), 0L) + 1);
        });

        return clicksByDay;
    }

    /**
     * Get detailed analytics for a time period
     */
    @Transactional(readOnly = true)
    public Map<String, Object> getDetailedAnalytics(String shortCode, LocalDateTime startTime, LocalDateTime endTime) {
        Map<String, Object> analytics = new HashMap<>();

        long totalClicks = analyticsEventRepository.countByShortCode(shortCode);
        analytics.put("total_clicks", totalClicks);
        analytics.put("clicks_by_country", getClicksByCountry(shortCode));
        analytics.put("clicks_by_device", getClicksByDevice(shortCode));
        analytics.put("clicks_by_day", getClicksByDay(shortCode));

        return analytics;
    }

    /**
     * Clean up old analytics data (retention policy)
     */
    @Transactional
    public void cleanupOldAnalytics(int daysRetention) {
        LocalDateTime cutoffDate = LocalDateTime.now().minusDays(daysRetention);
        analyticsEventRepository.deleteOlderThan(cutoffDate);
        log.info("Cleaned up analytics data older than {} days", daysRetention);
    }

    // ==================== Private Helper Methods ====================

    private void incrementClickCount(String shortCode) {
        try {
            String key = CLICKS_KEY + shortCode;
            redisTemplate.opsForValue().increment(key);
            // Set expiry to prevent memory leak
            redisTemplate.expire(key, java.time.Duration.ofDays(30));
        } catch (Exception e) {
            log.warn("Failed to increment click count in Redis", e);
        }
    }
}
