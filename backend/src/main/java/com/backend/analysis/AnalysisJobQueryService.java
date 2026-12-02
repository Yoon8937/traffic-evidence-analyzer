package com.backend.analysis;

import com.backend.analysis.dto.AnalysisJobDetailResponse;
import com.backend.analysis.dto.AnalysisJobListItem;
import com.backend.analysis.dto.AnalysisJobListRow;
import com.backend.analysis.dto.AnalysisJobPageResponse;
import com.backend.analysis.dto.AnalysisJobResultPayload;
import com.backend.analysis.dto.AnalysisJobSummaryResponse;
import com.backend.exception.JobNotFoundException;
import com.backend.exception.VideoValidationException;
import com.backend.video.Video;
import com.backend.video.VideoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AnalysisJobQueryService {

    private static final Logger log = LoggerFactory.getLogger(AnalysisJobQueryService.class);
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    private static final Set<String> JOB_STATUSES = Set.of(
            AnalysisJob.STATUS_PENDING,
            AnalysisJob.STATUS_PROCESSING,
            AnalysisJob.STATUS_COMPLETED,
            AnalysisJob.STATUS_FAILED
    );

    private final AnalysisJobRepository analysisJobRepository;
    private final AnalysisResultRepository analysisResultRepository;
    private final VideoRepository videoRepository;
    private final ObjectMapper objectMapper;

    public AnalysisJobQueryService(
            AnalysisJobRepository analysisJobRepository,
            AnalysisResultRepository analysisResultRepository,
            VideoRepository videoRepository,
            ObjectMapper objectMapper
    ) {
        this.analysisJobRepository = analysisJobRepository;
        this.analysisResultRepository = analysisResultRepository;
        this.videoRepository = videoRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public AnalysisJobSummaryResponse summarize(Long userId) {
        AnalysisJobSummaryResponse response = new AnalysisJobSummaryResponse();
        for (AnalysisJobRepository.StatusCountRow row : analysisJobRepository.countOwnedJobsByStatus(userId)) {
            long count = row.getCnt();
            response.setTotalCount(response.getTotalCount() + count);
            if (AnalysisJob.STATUS_PENDING.equals(row.getStatus())) {
                response.setPendingCount(count);
            } else if (AnalysisJob.STATUS_PROCESSING.equals(row.getStatus())) {
                response.setProcessingCount(count);
            } else if (AnalysisJob.STATUS_COMPLETED.equals(row.getStatus())) {
                response.setCompletedCount(count);
            } else if (AnalysisJob.STATUS_FAILED.equals(row.getStatus())) {
                response.setFailedCount(count);
            }
        }
        response.setInProgressCount(response.getPendingCount() + response.getProcessingCount());
        return response;
    }

    @Transactional(readOnly = true)
    public AnalysisJobPageResponse list(Long userId, String status, String filename, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = size < 1 ? DEFAULT_PAGE_SIZE : Math.min(size, MAX_PAGE_SIZE);
        String normalizedFilename = normalizeFilename(filename);
        List<String> statuses = resolveStatuses(status);
        log.info(
                "owned analysis job list requested. userId={}, status={}, filename={}, page={}, size={}",
                userId,
                status,
                normalizedFilename,
                safePage,
                safeSize
        );
        try {
            PageRequest pageable = PageRequest.of(safePage, safeSize);
            Page<AnalysisJobListRow> result = analysisJobRepository.findOwnedJobs(
                    userId,
                    statuses,
                    normalizedFilename,
                    pageable
            );
            enrichCompletedFlags(result.getContent());
            AnalysisJobPageResponse response = new AnalysisJobPageResponse();
            response.setContent(result.getContent().stream().map(this::toListItem).toList());
            response.setPage(result.getNumber());
            response.setSize(result.getSize());
            response.setTotalElements(result.getTotalElements());
            response.setTotalPages(result.getTotalPages());
            response.setFirst(result.isFirst());
            response.setLast(result.isLast());
            return response;
        } catch (RuntimeException e) {
            log.error(
                    "owned analysis job list failed. userId={}, status={}, filename={}, page={}, size={}, error_type={}",
                    userId,
                    status,
                    normalizedFilename,
                    safePage,
                    safeSize,
                    e.getClass().getName(),
                    e
            );
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public AnalysisJobDetailResponse getOwnedJob(Long userId, UUID jobId) {
        AnalysisJob job = analysisJobRepository.findOwnedById(jobId, userId)
                .orElseThrow(() -> new JobNotFoundException("analysis job not found"));
        Video video = videoRepository.findById(job.getVideoId())
                .orElseThrow(() -> new JobNotFoundException("analysis job not found"));
        AnalysisJobDetailResponse response = new AnalysisJobDetailResponse();
        response.setJobId(job.getId());
        response.setVideoId(job.getVideoId());
        response.setOriginalFilename(video.getOriginalFilename());
        response.setUploadedAt(video.getCreatedAt());
        response.setDurationSeconds(video.getDurationSeconds());
        response.setStatus(job.getStatus());
        response.setAcceptedAt(job.getAcceptedAt());
        response.setStartedAt(job.getStartedAt());
        response.setFinishedAt(job.getFinishedAt());
        if (AnalysisJob.STATUS_FAILED.equals(job.getStatus())) {
            response.setErrorCode(job.getErrorCode());
            response.setErrorMessage(job.getErrorMessage());
            response.setResult(null);
            return response;
        }
        if (AnalysisJob.STATUS_COMPLETED.equals(job.getStatus())) {
            response.setResult(toResultPayload(job.getId()));
            return response;
        }
        response.setResult(null);
        return response;
    }

    List<String> resolveStatuses(String status) {
        if (status == null || status.isBlank()) {
            return List.of(
                    AnalysisJob.STATUS_PENDING,
                    AnalysisJob.STATUS_PROCESSING,
                    AnalysisJob.STATUS_COMPLETED,
                    AnalysisJob.STATUS_FAILED
            );
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (STATUS_IN_PROGRESS.equals(normalized)) {
            return List.of(AnalysisJob.STATUS_PENDING, AnalysisJob.STATUS_PROCESSING);
        }
        if (!JOB_STATUSES.contains(normalized)) {
            throw new VideoValidationException("VALIDATION_FAILED", "지원하지 않는 status입니다.");
        }
        return List.of(normalized);
    }

    private void enrichCompletedFlags(List<AnalysisJobListRow> rows) {
        List<UUID> completedIds = rows.stream()
                .filter(row -> AnalysisJob.STATUS_COMPLETED.equals(row.getStatus()))
                .map(AnalysisJobListRow::getJobId)
                .toList();
        if (completedIds.isEmpty()) {
            return;
        }
        Map<UUID, AnalysisResultListFlags> byJobId = analysisResultRepository
                .findListFlagsByAnalysisJobIdIn(completedIds)
                .stream()
                .collect(Collectors.toMap(
                        AnalysisResultListFlags::getAnalysisJobId,
                        Function.identity(),
                        (left, right) -> left
                ));
        for (AnalysisJobListRow row : rows) {
            AnalysisResultListFlags flags = byJobId.get(row.getJobId());
            if (flags != null) {
                row.setIsValid(flags.getIsValid());
                row.setViolationDetected(flags.getViolationDetected());
            }
        }
    }

    private AnalysisJobListItem toListItem(AnalysisJobListRow row) {
        AnalysisJobListItem item = new AnalysisJobListItem();
        item.setJobId(row.getJobId());
        item.setVideoId(row.getVideoId());
        item.setOriginalFilename(row.getOriginalFilename());
        item.setUploadedAt(row.getUploadedAt());
        item.setDurationSeconds(row.getDurationSeconds());
        item.setStatus(row.getStatus());
        if (AnalysisJob.STATUS_FAILED.equals(row.getStatus())) {
            item.setErrorCode(row.getErrorCode());
            item.setErrorMessage(row.getErrorMessage());
        }
        if (AnalysisJob.STATUS_COMPLETED.equals(row.getStatus())) {
            item.setIsValid(row.getIsValid());
            item.setViolationDetected(row.getViolationDetected());
        }
        return item;
    }

    private AnalysisJobResultPayload toResultPayload(UUID jobId) {
        return analysisResultRepository.findDetailRowByAnalysisJobId(jobId)
                .map(row -> {
                    AnalysisJobResultPayload payload = new AnalysisJobResultPayload();
                    payload.setIsValid(row.getIsValid());
                    payload.setViolationDetected(row.getViolationDetected());
                    payload.setResultS3Key(row.getResultS3Key());
                    payload.setSummary(parseJson(row.getSummaryJson(), "analysis result summary was not valid JSON"));
                    payload.setResultData(parseJson(row.getResultDataJson(), "analysis result data was not valid JSON"));
                    return payload;
                })
                .orElse(null);
    }

    private JsonNode parseJson(String json, String warning) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (RuntimeException e) {
            log.warn(warning);
            return null;
        }
    }

    private String normalizeFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            return "";
        }
        return filename.trim();
    }
}
