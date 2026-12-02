package com.backend.analysis;

public class AnalysisResultDetailRow {

    private final Boolean isValid;
    private final Boolean violationDetected;
    private final String resultS3Key;
    private final String summaryJson;
    private final String resultDataJson;

    public AnalysisResultDetailRow(
            Boolean isValid,
            Boolean violationDetected,
            String resultS3Key,
            String summaryJson,
            String resultDataJson
    ) {
        this.isValid = isValid;
        this.violationDetected = violationDetected;
        this.resultS3Key = resultS3Key;
        this.summaryJson = summaryJson;
        this.resultDataJson = resultDataJson;
    }

    static AnalysisResultDetailRow fromNativeRow(Object[] row) {
        if (row == null || row.length < 5) {
            throw new IllegalArgumentException("analysis result detail row must contain 5 columns");
        }
        return new AnalysisResultDetailRow(
                AnalysisResultListFlags.toBoolean(row[0]),
                AnalysisResultListFlags.toBoolean(row[1]),
                toText(row[2]),
                toText(row[3]),
                toText(row[4])
        );
    }

    private static String toText(Object value) {
        return value == null ? null : value.toString();
    }

    public Boolean getIsValid() {
        return isValid;
    }

    public Boolean getViolationDetected() {
        return violationDetected;
    }

    public String getResultS3Key() {
        return resultS3Key;
    }

    public String getSummaryJson() {
        return summaryJson;
    }

    public String getResultDataJson() {
        return resultDataJson;
    }
}
