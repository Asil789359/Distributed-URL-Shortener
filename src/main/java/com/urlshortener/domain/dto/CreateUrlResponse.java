package com.urlshortener.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateUrlResponse {
    private String shortUrl;
    private String shortCode;
    private String originalUrl;
    private Long expiresInSeconds;
}
