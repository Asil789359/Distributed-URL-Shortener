package com.urlshortener.util;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Bucket4j;
import io.github.bucket4j.Refill;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate limiter using Token Bucket algorithm (Bucket4j)
 * Default: 100 requests per minute per IP
 */
@Component
@Slf4j
public class RateLimiter {

    @Value("${app.rate-limit.capacity:100}")
    private int capacity;

    @Value("${app.rate-limit.duration-minutes:1}")
    private int durationMinutes;

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public boolean allowRequest(String clientIp) {
        Bucket bucket = buckets.computeIfAbsent(clientIp, key -> createNewBucket());
        boolean allowed = bucket.tryConsume(1);

        if (!allowed) {
            log.warn("Rate limit exceeded for IP: {}", clientIp);
        }

        return allowed;
    }

    public int getRemainingTokens(String clientIp) {
        Bucket bucket = buckets.get(clientIp);
        if (bucket == null) {
            return capacity;
        }
        return (int) bucket.estimateAbilityToConsume(1).getRoundedTokensToConsume();
    }

    private Bucket createNewBucket() {
        Bandwidth limit = Bandwidth.classic(capacity, Refill.intervally(capacity, Duration.ofMinutes(durationMinutes)));
        return Bucket4j.builder()
                .addLimit(limit)
                .build();
    }

    public void reset(String clientIp) {
        buckets.remove(clientIp);
        log.debug("Reset rate limit for IP: {}", clientIp);
    }

    public void resetAll() {
        buckets.clear();
        log.info("Reset all rate limit buckets");
    }
}
