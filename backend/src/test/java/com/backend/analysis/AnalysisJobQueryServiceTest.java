package com.backend.analysis;

import com.backend.analysis.dto.AnalysisJobDetailResponse;
import com.backend.analysis.dto.AnalysisJobListRow;
import com.backend.analysis.dto.AnalysisJobPageResponse;
import com.backend.analysis.dto.AnalysisJobSummaryResponse;
import com.backend.exception.JobNotFoundException;
import com.backend.exception.VideoValidationException;
import com.backend.video.Video;
import com.backend.video.VideoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalysisJobQueryServiceTest {

    @Mock
    private AnalysisJobRepository analysisJobRepository;
    @Mock
    private AnalysisResultRepository analysisResultRepository;
    @Mock
    private VideoRepository videoRepository;

    private AnalysisJobQueryService service;

    @BeforeEach
    void setUp() {
        service = new AnalysisJobQueryService(
                analysisJobRepository,
                analysisResultRepository,
                videoRepository,
                JsonMapper.builder().build()
        );
    }

    @Test
    void summarizeAggregatesOwnedStatusCounts() {
        List<AnalysisJobRepository.StatusCountRow> counts = List.of(
                statusCount(AnalysisJob.STATUS_PENDING, 2),
                statusCount(AnalysisJob.STATUS_PROCESSING, 1),
                statusCount(AnalysisJob.STATUS_COMPLETED, 4),
                statusCount(AnalysisJob.STATUS_FAILED, 3)
        );
        when(analysisJobRepository.countOwnedJobsByStatus(7L)).thenReturn(counts);

        AnalysisJobSummaryResponse response = service.summarize(7L);

        assertEquals(10, response.getTotalCount());
        assertEquals(2, response.getPendingCount());
        assertEquals(1, response.getProcessingCount());
        assertEquals(3, response.getInProgressCount());
        assertEquals(4, response.getCompletedCount());
        assertEquals(3, response.getFailedCount());
        verify(analysisJobRepository).countOwnedJobsByStatus(7L);
    }

    @Test
    void summarizeReturnsZerosWhenUserHasNoJobs() {
        when(analysisJobRepository.countOwnedJobsByStatus(9L)).thenReturn(List.of());

        AnalysisJobSummaryResponse response = service.summarize(9L);

        assertEquals(0, response.getTotalCount());
        assertEquals(0, response.getInProgressCount());
        assertEquals(0, response.getCompletedCount());
        assertEquals(0, response.getFailedCount());
    }

    @Test
    void listPassesUserIdAndHidesOtherUsersByQuery() {
        when(analysisJobRepository.findOwnedJobs(eq(7L), any(), eq(""), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        service.list(7L, null, null, 0, 20);

        ArgumentCaptor<Long> userId = ArgumentCaptor.forClass(Long.class);
        verify(analysisJobRepository).findOwnedJobs(userId.capture(), any(), eq(""), any());
        assertEquals(7L, userId.getValue());
    }

    @Test
    void listInProgressFiltersPendingAndProcessing() {
        when(analysisJobRepository.findOwnedJobs(eq(7L), any(), eq(""), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        service.list(7L, "IN_PROGRESS", null, 0, 20);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<String>> statuses = ArgumentCaptor.forClass(Collection.class);
        verify(analysisJobRepository).findOwnedJobs(eq(7L), statuses.capture(), eq(""), any());
        assertEquals(List.of(AnalysisJob.STATUS_PENDING, AnalysisJob.STATUS_PROCESSING), List.copyOf(statuses.getValue()));
    }

    @Test
    void listFilenameIsPassedToRepository() {
        when(analysisJobRepository.findOwnedJobs(eq(7L), any(), eq("test14"), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        service.list(7L, null, "test14", 0, 20);

        verify(analysisJobRepository).findOwnedJobs(eq(7L), any(), eq("test14"), any());
    }

    @Test
    void listPaginationUsesRequestedPageAndClampsSize() {
        when(analysisJobRepository.findOwnedJobs(eq(7L), any(), eq(""), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 100), 120));

        AnalysisJobPageResponse response = service.list(7L, null, null, 1, 500);

        ArgumentCaptor<PageRequest> pageable = ArgumentCaptor.forClass(PageRequest.class);
        verify(analysisJobRepository).findOwnedJobs(eq(7L), any(), eq(""), pageable.capture());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(100, pageable.getValue().getPageSize());
        assertEquals(1, response.getPage());
        assertEquals(100, response.getSize());
        assertEquals(120, response.getTotalElements());
        assertEquals(2, response.getTotalPages());
        assertTrue(response.isLast());
    }

    @Test
    void listExposesFailedErrorsAndCompletedFlagsOnly() {
        UUID failedId = UUID.randomUUID();
        UUID completedId = UUID.randomUUID();
        UUID pendingId = UUID.randomUUID();
        when(analysisJobRepository.findOwnedJobs(eq(7L), any(), eq(""), any())).thenReturn(new PageImpl<>(List.of(
                listRow(pendingId, AnalysisJob.STATUS_PENDING, "RETRY", "wait", true, true),
                listRow(failedId, AnalysisJob.STATUS_FAILED, "ANALYSIS_FAILED", "boom", true, true),
                listRow(completedId, AnalysisJob.STATUS_COMPLETED, "X", "y", null, null)
        )));
        when(analysisResultRepository.findListFlagsByAnalysisJobIdIn(List.of(completedId)))
                .thenReturn(List.of(new AnalysisResultListFlags(completedId, Boolean.TRUE, Boolean.FALSE)));

        AnalysisJobPageResponse response = service.list(7L, null, null, 0, 20);

        assertNull(response.getContent().get(0).getErrorCode());
        assertNull(response.getContent().get(0).getIsValid());
        assertEquals("ANALYSIS_FAILED", response.getContent().get(1).getErrorCode());
        assertEquals("boom", response.getContent().get(1).getErrorMessage());
        assertNull(response.getContent().get(1).getIsValid());
        assertEquals(Boolean.TRUE, response.getContent().get(2).getIsValid());
        assertEquals(Boolean.FALSE, response.getContent().get(2).getViolationDetected());
        assertNull(response.getContent().get(2).getErrorCode());
    }

    @Test
    void invalidStatusIsRejected() {
        VideoValidationException ex = assertThrows(
                VideoValidationException.class,
                () -> service.list(7L, "UNKNOWN", null, 0, 20)
        );
        assertEquals("VALIDATION_FAILED", ex.getCode());
    }

    @Test
    void detailReturnsOwnedPendingJobWithoutResult() {
        UUID jobId = UUID.randomUUID();
        UUID videoId = UUID.randomUUID();
        AnalysisJob job = AnalysisJob.pendingJob(videoId);
        job.setId(jobId);
        Video video = video(videoId, "clip.MOV");
        when(analysisJobRepository.findOwnedById(jobId, 7L)).thenReturn(Optional.of(job));
        when(videoRepository.findById(videoId)).thenReturn(Optional.of(video));

        AnalysisJobDetailResponse response = service.getOwnedJob(7L, jobId);

        assertEquals(jobId, response.getJobId());
        assertEquals("clip.MOV", response.getOriginalFilename());
        assertEquals(AnalysisJob.STATUS_PENDING, response.getStatus());
        assertNull(response.getResult());
        assertNull(response.getErrorCode());
    }

    @Test
    void detailOfOtherUsersJobIsNotFound() {
        UUID jobId = UUID.randomUUID();
        when(analysisJobRepository.findOwnedById(jobId, 7L)).thenReturn(Optional.empty());

        assertThrows(JobNotFoundException.class, () -> service.getOwnedJob(7L, jobId));
    }

    @Test
    void detailCompletedIncludesParsedSummaryAndResultData() {
        UUID jobId = UUID.randomUUID();
        UUID videoId = UUID.randomUUID();
        AnalysisJob job = AnalysisJob.pendingJob(videoId);
        job.setId(jobId);
        job.setStatus(AnalysisJob.STATUS_COMPLETED);
        Video video = video(videoId, "done.MOV");
        JsonNode data = JsonMapper.builder().build().readTree("{\"is_valid\":true}");
        AnalysisResultDetailRow row = new AnalysisResultDetailRow(
                Boolean.TRUE,
                Boolean.TRUE,
                "results/video.mp4",
                "{\"frames\":12,\"track_count\":3}",
                "{\"is_valid\":true}"
        );
        when(analysisJobRepository.findOwnedById(jobId, 7L)).thenReturn(Optional.of(job));
        when(videoRepository.findById(videoId)).thenReturn(Optional.of(video));
        when(analysisResultRepository.findDetailRowByAnalysisJobId(jobId)).thenReturn(Optional.of(row));

        AnalysisJobDetailResponse response = service.getOwnedJob(7L, jobId);

        assertEquals(Boolean.TRUE, response.getResult().getIsValid());
        assertEquals(Boolean.TRUE, response.getResult().getViolationDetected());
        assertEquals("results/video.mp4", response.getResult().getResultS3Key());
        assertEquals(12, response.getResult().getSummary().get("frames").intValue());
        assertEquals(3, response.getResult().getSummary().get("track_count").intValue());
        assertEquals(data, response.getResult().getResultData());
        assertNull(response.getErrorCode());
    }

    @Test
    void detailFailedIncludesErrorAndNullResult() {
        UUID jobId = UUID.randomUUID();
        UUID videoId = UUID.randomUUID();
        AnalysisJob job = AnalysisJob.pendingJob(videoId);
        job.setId(jobId);
        job.setStatus(AnalysisJob.STATUS_FAILED);
        job.setErrorCode(AnalysisJob.ERROR_PROCESSING_TIMEOUT);
        job.setErrorMessage("timed out");
        when(analysisJobRepository.findOwnedById(jobId, 7L)).thenReturn(Optional.of(job));
        when(videoRepository.findById(videoId)).thenReturn(Optional.of(video(videoId, "fail.MOV")));

        AnalysisJobDetailResponse response = service.getOwnedJob(7L, jobId);

        assertEquals(AnalysisJob.ERROR_PROCESSING_TIMEOUT, response.getErrorCode());
        assertEquals("timed out", response.getErrorMessage());
        assertNull(response.getResult());
    }

    private AnalysisJobRepository.StatusCountRow statusCount(String status, long count) {
        AnalysisJobRepository.StatusCountRow row = mock(AnalysisJobRepository.StatusCountRow.class);
        when(row.getStatus()).thenReturn(status);
        when(row.getCnt()).thenReturn(count);
        return row;
    }

    private AnalysisJobListRow listRow(
            UUID jobId,
            String status,
            String errorCode,
            String errorMessage,
            Boolean isValid,
            Boolean violationDetected
    ) {
        return new AnalysisJobListRow(
                jobId,
                UUID.randomUUID(),
                "clip.MOV",
                LocalDateTime.of(2026, 12, 1, 1, 0),
                BigDecimal.ONE,
                status,
                errorCode,
                errorMessage,
                isValid,
                violationDetected
        );
    }

    private Video video(UUID videoId, String filename) {
        Video video = new Video();
        video.setId(videoId);
        video.setOriginalFilename(filename);
        video.setCreatedAt(LocalDateTime.of(2026, 12, 1, 8, 0));
        video.setDurationSeconds(new BigDecimal("12.500"));
        return video;
    }
}
