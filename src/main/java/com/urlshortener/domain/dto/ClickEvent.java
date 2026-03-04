package com.urlshortener.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import com.fasterxml.jackson.annotation.JsonProperty;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClickEvent {
    @JsonProperty("short_code")
    private String shortCode;

    @JsonProperty("timestamp")
    private Long timestamp;

    @JsonProperty("ip_address")
    private String ipAddress;

    @JsonProperty("user_agent")
    private String userAgent;

    @JsonProperty("referrer")
    private String referrer;

    @JsonProperty("country")
    private String country;

    @JsonProperty("device_type")
    private String deviceType;
}
