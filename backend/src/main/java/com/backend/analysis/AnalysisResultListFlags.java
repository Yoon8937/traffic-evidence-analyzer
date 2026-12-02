package com.backend.analysis;

import java.util.UUID;

public class AnalysisResultListFlags {

    private final UUID analysisJobId;
    private final Boolean isValid;
    private final Boolean violationDetected;

    public AnalysisResultListFlags(UUID analysisJobId, Boolean isValid, Boolean violationDetected) {
        this.analysisJobId = analysisJobId;
        this.isValid = isValid;
        this.violationDetected = violationDetected;
    }

    static AnalysisResultListFlags fromNativeRow(Object[] row) {
        if (row == null || row.length < 3) {
            throw new IllegalArgumentException("analysis result flag row must contain 3 columns");
        }
        return new AnalysisResultListFlags(toUuid(row[0]), toBoolean(row[1]), toBoolean(row[2]));
    }

    static UUID toUuid(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof UUID uuid) {
            return uuid;
        }
        return UUID.fromString(value.toString());
    }

    static Boolean toBoolean(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        String text = value.toString().trim();
        if ("t".equalsIgnoreCase(text) || "true".equalsIgnoreCase(text) || "1".equals(text)) {
            return Boolean.TRUE;
        }
        if ("f".equalsIgnoreCase(text) || "false".equalsIgnoreCase(text) || "0".equals(text)) {
            return Boolean.FALSE;
        }
        return Boolean.valueOf(text);
    }

    public UUID getAnalysisJobId() {
        return analysisJobId;
    }

    public Boolean getIsValid() {
        return isValid;
    }

    public Boolean getViolationDetected() {
        return violationDetected;
    }
}
