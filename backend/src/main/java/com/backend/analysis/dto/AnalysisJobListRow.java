package com.backend.analysis.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public class AnalysisJobListRow {

    private final UUID jobId;
    private final UUID videoId;
    private final String originalFilename;
    private final LocalDateTime uploadedAt;
    private final BigDecimal durationSeconds;
    private final String status;
    private final String errorCode;
    private final String errorMessage;
    private Boolean isValid;
    private Boolean violationDetected;

    public AnalysisJobListRow(
            UUID jobId,
            UUID videoId,
            String originalFilename,
            LocalDateTime uploadedAt,
            BigDecimal durationSeconds,
            String status,
            String errorCode,
            String errorMessage
    ) {
        this(jobId, videoId, originalFilename, uploadedAt, durationSeconds, status, errorCode, errorMessage, null, null);
    }

    public AnalysisJobListRow(
            UUID jobId,
            UUID videoId,
            String originalFilename,
            LocalDateTime uploadedAt,
            BigDecimal durationSeconds,
            String status,
            String errorCode,
            String errorMessage,
            Boolean isValid,
            Boolean violationDetected
    ) {
        this.jobId = jobId;
        this.videoId = videoId;
        this.originalFilename = originalFilename;
        this.uploadedAt = uploadedAt;
        this.durationSeconds = durationSeconds;
        this.status = status;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.isValid = isValid;
        this.violationDetected = violationDetected;
    }

    public UUID getJobId() {
        return jobId;
    }

    public UUID getVideoId() {
        return videoId;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }

    public BigDecimal getDurationSeconds() {
        return durationSeconds;
    }

    public String getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public Boolean getIsValid() {
        return isValid;
    }

    public void setIsValid(Boolean isValid) {
        this.isValid = isValid;
    }

    public Boolean getViolationDetected() {
        return violationDetected;
    }

    public void setViolationDetected(Boolean violationDetected) {
        this.violationDetected = violationDetected;
    }
}
