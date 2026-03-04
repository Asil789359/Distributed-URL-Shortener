package com.urlshortener.controller;

import com.urlshortener.service.UrlService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.view.RedirectView;

@RestController
@Slf4j
@Tag(name = "Redirect", description = "URL redirect endpoint")
public class RedirectController {

    @Autowired
    private UrlService urlService;

    /**
     * Redirect from short code to original URL
     * GET /{shortCode}
     */
    @GetMapping("/{shortCode}")
    @Operation(summary = "Redirect to original URL", description = "Get redirected to the original URL")
    public RedirectView redirect(
            @PathVariable String shortCode,
            HttpServletRequest httpRequest) {

        try {
            String originalUrl = urlService.getOriginalUrl(shortCode);
            log.info("Redirecting from {} to original URL", shortCode);
            RedirectView redirectView = new RedirectView(originalUrl);
            redirectView.setStatusCode(HttpStatus.FOUND); // 302
            return redirectView;
        } catch (Exception e) {
            log.error("Error redirecting short code: {}", shortCode, e);
            throw e;
        }
    }
}
