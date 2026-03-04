package com.urlshortener.service;

import com.urlshortener.domain.dto.CreateUrlRequest;
import com.urlshortener.domain.dto.CreateUrlResponse;
import com.urlshortener.domain.dto.UrlStatsResponse;
import com.urlshortener.domain.entity.Url;
import com.urlshortener.exception.UrlNotFoundException;
import com.urlshortener.exception.UrlExpiredException;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.DuplicateAliasException;
import com.urlshortener.repository.UrlRepository;
import com.urlshortener.util.Base62Encoder;
import com.urlshortener.util.SnowflakeIdGenerator;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.net.MalformedURLException;
import java.net.URL;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
@Transactional
public class UrlService {

    private static final String CACHE_KEY_PREFIX = "url:";
    private static final long CACHE_TTL_SECONDS = 86400; // 24 hours
    private static final String CLICK_EVENTS_TOPIC = "url-click-events";

    @Autowired
    private UrlRepository urlRepository;

    @Autowired
    private SnowflakeIdGenerator snowflakeIdGenerator;

    @Autowired
    private Base62Encoder base62Encoder;

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private AnalyticsService analyticsService;

    @Value("${app.domain:https://short.ly}")
    private String appDomain;

    @Value("${app.url-blacklist:}")
    private String urlBlacklist;

    /**
     * Create a new short URL
     */
    @CircuitBreaker(name = "urlService", fallbackMethod = "createUrlFallback")
    @Retry(name = "urlService")
    public CreateUrlResponse createShortUrl(CreateUrlRequest request) {
        validateUrl(request.getOriginalUrl());

        // Check for custom alias
        if (request.hasCustomAlias()) {
            if (urlRepository.existsByCustomAlias(request.getCustomAlias())) {
                throw new DuplicateAliasException("Custom alias already exists: " + request.getCustomAlias());
            }
            String alias = request.getCustomAlias();
            Url url = Url.builder()
                    .customAlias(alias)
                    .originalUrl(request.getOriginalUrl())
                    .expiresAt(request.getExpiresAt())
                    .build();

            Url saved = urlRepository.save(url);
            cacheUrl(alias, saved);
            log.info("Created custom short URL with alias: {}", alias);
            return buildResponse(alias, saved);
        }

        // Generate Snowflake ID and convert to Base62
        long id = snowflakeIdGenerator.nextId();
        String shortCode = base62Encoder.encode(id);

        // Ensure uniqueness (rare collision)
        while (urlRepository.existsByShortCode(shortCode)) {
            id = snowflakeIdGenerator.nextId();
            shortCode = base62Encoder.encode(id);
        }

        Url url = Url.builder()
                .shortCode(shortCode)
                .originalUrl(request.getOriginalUrl())
                .expiresAt(request.getExpiresAt())
                .clickCount(0L)
                .isActive(true)
                .build();

        Url saved = urlRepository.save(url);
        cacheUrl(shortCode, saved);

        log.info("Created short URL: {} -> {}", shortCode, request.getOriginalUrl());
        return buildResponse(shortCode, saved);
    }

    /**
     * Redirect method - returns original URL on cache hit or DB fetch
     */
    @CircuitBreaker(name = "urlService", fallbackMethod = "getUrlFallback")
    @Retry(name = "urlService")
    @Transactional(readOnly = true)
    public String getOriginalUrl(String shortCode) {
        // Check cache first
        String originalUrl = getFromCache(shortCode);
        if (originalUrl != null) {
            incrementClickCount(shortCode, true); // Cache hit
            log.debug("Cache HIT for short code: {}", shortCode);
            return originalUrl;
        }

        // Fetch from database
        Url url = urlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new UrlNotFoundException("URL not found for short code: " + shortCode));

        if (url.isExpired() || !url.getIsActive()) {
            throw new UrlExpiredException("URL has expired for short code: " + shortCode);
        }

        cacheUrl(shortCode, url);
        incrementClickCount(shortCode, false); // Cache miss
        log.debug("Cache MISS for short code: {}", shortCode);
        return url.getOriginalUrl();
    }

    /**
     * Get URL statistics
     */
    @Cacheable(value = "urlStats", key = "#shortCode", unless = "#result == null")
    @Transactional(readOnly = true)
    public UrlStatsResponse getUrlStats(String shortCode) {
        Url url = urlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new UrlNotFoundException("URL not found: " + shortCode));

        long totalClicks = analyticsService.getTotalClicks(shortCode);
        Double cacheHitRatio = getCacheHitRatio(shortCode);

        return UrlStatsResponse.builder()
                .shortCode(shortCode)
                .originalUrl(url.getOriginalUrl())
                .totalClicks(totalClicks)
                .createdAt(url.getCreatedAt())
                .expiresAt(url.getExpiresAt())
                .isActive(url.getIsActive())
                .cacheHitRatio(cacheHitRatio)
                .clicksByCountry(analyticsService.getClicksByCountry(shortCode))
                .clicksByDevice(analyticsService.getClicksByDevice(shortCode))
                .clicksByDay(analyticsService.getClicksByDay(shortCode))
                .build();
    }

    /**
     * Delete a short URL
     */
    @CacheEvict(value = "urlStats", key = "#shortCode")
    public void deleteUrl(String shortCode) {
        Url url = urlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new UrlNotFoundException("URL not found: " + shortCode));

        url.setIsActive(false);
        urlRepository.save(url);
        removeFromCache(shortCode);

        log.info("Deleted short URL: {}", shortCode);
    }

    /**
     * Fallback method for circuit breaker
     */
    public CreateUrlResponse createUrlFallback(CreateUrlRequest request, Exception ex) {
        log.error("Circuit breaker fallback for createShortUrl", ex);
        throw new RuntimeException("Service temporarily unavailable", ex);
    }

    /**
     * Fallback method for get URL
     */
    public String getUrlFallback(String shortCode, Exception ex) {
        log.error("Circuit breaker fallback for getOriginalUrl", ex);
        throw new RuntimeException("Service temporarily unavailable", ex);
    }

    // ==================== Private Helper Methods ====================

    private void validateUrl(String originalUrl) {
        try {
            new URL(originalUrl);
        } catch (MalformedURLException e) {
            throw new InvalidUrlException("Invalid URL format: " + originalUrl);
        }

        // Check blacklist
        if (urlBlacklist != null && !urlBlacklist.isEmpty()) {
            for (String blacklistedDomain : urlBlacklist.split(",")) {
                if (originalUrl.contains(blacklistedDomain.trim())) {
                    throw new InvalidUrlException("URL domain is blacklisted: " + originalUrl);
                }
            }
        }
    }

    private void cacheUrl(String shortCode, Url url) {
        try {
            String key = CACHE_KEY_PREFIX + shortCode;
            redisTemplate.opsForValue().set(key, url.getOriginalUrl(), Duration.ofSeconds(CACHE_TTL_SECONDS));
            log.debug("Cached URL: {}", shortCode);
        } catch (Exception e) {
            log.warn("Failed to cache URL: {}", shortCode, e);
            // Non-blocking failure - continue without cache
        }
    }

    private String getFromCache(String shortCode) {
        try {
            String key = CACHE_KEY_PREFIX + shortCode;
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("Failed to retrieve from cache for: {}", shortCode, e);
            return null;
        }
    }

    private void removeFromCache(String shortCode) {
        try {
            String key = CACHE_KEY_PREFIX + shortCode;
            redisTemplate.delete(key);
        } catch (Exception e) {
            log.warn("Failed to remove from cache: {}", shortCode, e);
        }
    }

    private void incrementClickCount(String shortCode, boolean cacheHit) {
        // Publish async event to Kafka
        try {
            long timestamp = System.currentTimeMillis();
            String eventJson = String.format(
                    "{\"short_code\":\"%s\",\"timestamp\":%d,\"cache_hit\":%s}",
                    shortCode, timestamp, cacheHit
            );
            kafkaTemplate.send(CLICK_EVENTS_TOPIC, shortCode, eventJson);
        } catch (Exception e) {
            log.warn("Failed to publish click event for: {}", shortCode, e);
        }
    }

    private Double getCacheHitRatio(String shortCode) {
        try {
            String cacheHitsKey = "cache:hits:" + shortCode;
            String cacheMissesKey = "cache:misses:" + shortCode;

            Long hits = redisTemplate.opsForValue().increment(cacheHitsKey, 0);
            Long misses = redisTemplate.opsForValue().increment(cacheMissesKey, 0);

            if (hits == null || misses == null || (hits + misses) == 0) {
                return 0.0;
            }

            return (double) hits / (hits + misses);
        } catch (Exception e) {
            log.debug("Failed to calculate cache hit ratio", e);
            return 0.0;
        }
    }

    private CreateUrlResponse buildResponse(String shortCode, Url url) {
        long expiresInSeconds = url.getExpiresAt() != null
                ? Duration.between(LocalDateTime.now(), url.getExpiresAt()).getSeconds()
                : -1;

        return CreateUrlResponse.builder()
                .shortUrl(appDomain + "/" + shortCode)
                .shortCode(shortCode)
                .originalUrl(url.getOriginalUrl())
                .expiresInSeconds(expiresInSeconds)
                .build();
    }
}
