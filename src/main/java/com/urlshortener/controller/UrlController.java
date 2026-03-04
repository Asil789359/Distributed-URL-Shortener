package com.urlshortener.controller;

import com.urlshortener.domain.dto.CreateUrlRequest;
import com.urlshortener.domain.dto.CreateUrlResponse;
import com.urlshortener.domain.dto.UrlStatsResponse;
import com.urlshortener.service.UrlService;
import com.urlshortener.util.RateLimiter;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/urls")
@Slf4j
@Tag(name = "URL Shortener", description = "URL shortening and management endpoints")
public class UrlController {

    @Autowired
    private UrlService urlService;

    @Autowired
    private RateLimiter rateLimiter;

    /**
     * Create a new short URL
     * POST /api/v1/urls
     */
    @PostMapping
    @Operation(summary = "Create a short URL", description = "Generate a new short URL from a long URL")
    public ResponseEntity<CreateUrlResponse> createShortUrl(
            @Valid @RequestBody CreateUrlRequest request,
            HttpServletRequest httpRequest) {

        String clientIp = getClientIp(httpRequest);
        if (!rateLimiter.allowRequest(clientIp)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        CreateUrlResponse response = urlService.createShortUrl(request);
        log.info("Created short URL: {} from IP: {}", response.getShortCode(), clientIp);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    /**
     * Get URL statistics
     * GET /api/v1/urls/{shortCode}/stats
     */
    @GetMapping("/{shortCode}/stats")
    @Operation(summary = "Get URL statistics", description = "Retrieve analytics for a short URL")
    public ResponseEntity<UrlStatsResponse> getUrlStats(
            @PathVariable String shortCode,
            HttpServletRequest httpRequest) {

        String clientIp = getClientIp(httpRequest);
        if (!rateLimiter.allowRequest(clientIp)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        UrlStatsResponse stats = urlService.getUrlStats(shortCode);
        return ResponseEntity.ok(stats);
    }

    /**
     * Delete a short URL
     * DELETE /api/v1/urls/{shortCode}
     */
    @DeleteMapping("/{shortCode}")
    @Operation(summary = "Delete a short URL", description = "Deactivate a short URL")
    public ResponseEntity<Void> deleteUrl(
            @PathVariable String shortCode,
            HttpServletRequest httpRequest) {

        String clientIp = getClientIp(httpRequest);
        if (!rateLimiter.allowRequest(clientIp)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }

        urlService.deleteUrl(shortCode);
        return ResponseEntity.noContent().build();
    }

    /**
     * Health check endpoint
     */
    @GetMapping("/health")
    @Operation(summary = "Health check", description = "Check if the service is running")
    public ResponseEntity<String> health() {
        return ResponseEntity.ok("OK");
    }

    // ==================== Private Helper Methods ====================

    private String getClientIp(HttpServletRequest httpRequest) {
        String xForwardedFor = httpRequest.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return httpRequest.getRemoteAddr();
    }
}
