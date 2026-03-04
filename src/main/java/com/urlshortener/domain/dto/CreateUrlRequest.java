package com.urlshortener.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateUrlRequest {

    @NotBlank(message = "Original URL is required")
    private String originalUrl;

    @Size(min = 3, max = 10, message = "Custom alias must be between 3 and 10 characters")
    private String customAlias;

    private LocalDateTime expiresAt;

    private String description;

    public boolean hasCustomAlias() {
        return customAlias != null && !customAlias.isBlank();
    }
}
