package com.backend.analysis.dto;

import tools.jackson.databind.JsonNode;

public class AnalysisJobResultPayload {

    private Boolean isValid;
    private Boolean violationDetected;
    private String resultS3Key;
    private JsonNode summary;
    private JsonNode resultData;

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

    public String getResultS3Key() {
        return resultS3Key;
    }

    public void setResultS3Key(String resultS3Key) {
        this.resultS3Key = resultS3Key;
    }

    public JsonNode getSummary() {
        return summary;
    }

    public void setSummary(JsonNode summary) {
        this.summary = summary;
    }

    public JsonNode getResultData() {
        return resultData;
    }

    public void setResultData(JsonNode resultData) {
        this.resultData = resultData;
    }
}
