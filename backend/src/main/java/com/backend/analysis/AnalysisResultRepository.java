package com.backend.analysis;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AnalysisResultRepository extends JpaRepository<AnalysisResult, UUID> {

    Optional<AnalysisResult> findByAnalysisJobId(UUID analysisJobId);

    @Query(
            value = """
                    SELECT analysis_job_id, is_valid, violation_detected
                    FROM analysis_results
                    WHERE analysis_job_id IN (:analysisJobIds)
                    """,
            nativeQuery = true
    )
    List<Object[]> findListFlagRowsByAnalysisJobIdIn(@Param("analysisJobIds") Collection<UUID> analysisJobIds);

    default List<AnalysisResultListFlags> findListFlagsByAnalysisJobIdIn(Collection<UUID> analysisJobIds) {
        if (analysisJobIds == null || analysisJobIds.isEmpty()) {
            return List.of();
        }
        return findListFlagRowsByAnalysisJobIdIn(analysisJobIds).stream()
                .map(AnalysisResultListFlags::fromNativeRow)
                .toList();
    }

    @Query(
            value = """
                    SELECT is_valid, violation_detected, result_s3_key, summary, CAST(result_data AS text)
                    FROM analysis_results
                    WHERE analysis_job_id = :analysisJobId
                    """,
            nativeQuery = true
    )
    List<Object[]> findDetailRowsByAnalysisJobId(@Param("analysisJobId") UUID analysisJobId);

    default Optional<AnalysisResultDetailRow> findDetailRowByAnalysisJobId(UUID analysisJobId) {
        List<Object[]> rows = findDetailRowsByAnalysisJobId(analysisJobId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(AnalysisResultDetailRow.fromNativeRow(rows.get(0)));
    }
}
