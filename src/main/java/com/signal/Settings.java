package com.signal;

import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.*;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("signal")
public record Settings(
    String mode,
    boolean worker,
    boolean egressVerified,
    @Min(1) @Max(100) int maxPages,
    @Min(0) @Max(5) int maxDepth,
    @Min(1) @Max(300) int maxDestinations,
    @Min(10) @Max(600) int maxRequests,
    @Min(30) @Max(900) int deadlineSeconds,
    @Min(1) @Max(30) int fetchSeconds,
    @Min(1) @Max(365) int retentionDays,
    boolean performanceEnabled,
    String performanceUrl,
    boolean llmEnabled,
    String geminiApiKey,
    String geminiModel,
    boolean providerLimitsVerified,
    @Min(512) @Max(3000) int llmMaxInputTokens,
    @Min(100) @Max(1000) int llmMaxOutputTokens,
    @Min(1) @Max(2) int llmRequestsPerMinute,
    @Min(1) @Max(20) int llmRequestsPerDay,
    @Min(1000) @Max(8000) int llmInputTokensPerMinute,
    @Min(1000) @Max(60000) int llmTotalTokensPerDay) {
  @PostConstruct
  void validateProduction() {
    if (!java.util.Set.of("development", "production").contains(mode))
      throw new IllegalStateException("Invalid deployment mode");
    if ("production".equals(mode) && !egressVerified)
      throw new IllegalStateException("Production egress verification is required");
  }

  public boolean aiConfigured() {
    return llmEnabled
        && providerLimitsVerified
        && geminiApiKey != null
        && !geminiApiKey.isBlank()
        && geminiModel != null
        && !geminiModel.isBlank();
  }

  // Do not let record-generated toString leak a credential in diagnostics.
  @Override
  public String toString() {
    return "Settings[mode=" + mode + ", secrets=hidden]";
  }
}
