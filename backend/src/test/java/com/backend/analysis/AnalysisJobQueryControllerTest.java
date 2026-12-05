package com.backend.analysis;

import com.backend.analysis.dto.AnalysisJobDetailResponse;
import com.backend.analysis.dto.AnalysisJobListItem;
import com.backend.analysis.dto.AnalysisJobPageResponse;
import com.backend.analysis.dto.AnalysisJobResultPayload;
import com.backend.analysis.dto.AnalysisJobSummaryResponse;
import com.backend.auth.jwt.JwtAuthenticationFilter;
import com.backend.auth.jwt.JwtTokenProvider;
import com.backend.config.InternalTokenAuthenticationFilter;
import com.backend.config.JwtAuthenticationEntryPoint;
import com.backend.config.SecurityConfig;
import com.backend.exception.GlobalExceptionHandler;
import com.backend.exception.JobNotFoundException;
import com.backend.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AnalysisJobQueryController.class)
@Import({
        SecurityConfig.class,
        InternalTokenAuthenticationFilter.class,
        JwtAuthenticationFilter.class,
        JwtTokenProvider.class,
        JwtAuthenticationEntryPoint.class,
        GlobalExceptionHandler.class
})
@TestPropertySource(properties = {
        "app.spring.internal-token=spring-callback-token",
        "app.jwt.secret=local-dev-only-change-this-secret-key-32b",
        "app.jwt.expiration-ms=3600000"
})
class AnalysisJobQueryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @MockitoBean
    private AnalysisJobQueryService analysisJobQueryService;

    @Test
    void summaryRequiresJwt() throws Exception {
        mockMvc.perform(get("/api/analysis-jobs/summary"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsStringIgnoringCase("charset=UTF-8")))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("인증이 필요합니다."))
                .andExpect(jsonPath("$.errors").value(nullValue()));
        verify(analysisJobQueryService, never()).summarize(any());
    }

    @Test
    void summaryReturnsOwnedCounts() throws Exception {
        AnalysisJobSummaryResponse response = new AnalysisJobSummaryResponse();
        response.setTotalCount(5);
        response.setCompletedCount(2);
        response.setInProgressCount(2);
        response.setPendingCount(1);
        response.setProcessingCount(1);
        response.setFailedCount(1);
        when(analysisJobQueryService.summarize(7L)).thenReturn(response);

        mockMvc.perform(get("/api/analysis-jobs/summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(5))
                .andExpect(jsonPath("$.completedCount").value(2))
                .andExpect(jsonPath("$.inProgressCount").value(2))
                .andExpect(jsonPath("$.pendingCount").value(1))
                .andExpect(jsonPath("$.processingCount").value(1))
                .andExpect(jsonPath("$.failedCount").value(1));
    }

    @Test
    void listUsesAuthenticatedUser() throws Exception {
        AnalysisJobPageResponse page = new AnalysisJobPageResponse();
        AnalysisJobListItem item = new AnalysisJobListItem();
        item.setJobId(UUID.randomUUID());
        item.setStatus(AnalysisJob.STATUS_PENDING);
        item.setOriginalFilename("mine.MOV");
        page.setContent(List.of(item));
        page.setPage(0);
        page.setSize(20);
        page.setTotalElements(1);
        page.setTotalPages(1);
        page.setFirst(true);
        page.setLast(true);
        when(analysisJobQueryService.list(eq(7L), eq(null), eq(null), eq(0), eq(20))).thenReturn(page);

        mockMvc.perform(get("/api/analysis-jobs")
                        .header(HttpHeaders.AUTHORIZATION, bearer(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].originalFilename").value("mine.MOV"))
                .andExpect(jsonPath("$.totalElements").value(1));
        verify(analysisJobQueryService).list(7L, null, null, 0, 20);
    }

    @Test
    void listPassesInProgressAndFilenameAndPage() throws Exception {
        when(analysisJobQueryService.list(eq(7L), eq("IN_PROGRESS"), eq("test14"), eq(1), eq(10)))
                .thenReturn(new AnalysisJobPageResponse());

        mockMvc.perform(get("/api/analysis-jobs")
                        .param("status", "IN_PROGRESS")
                        .param("filename", "test14")
                        .param("page", "1")
                        .param("size", "10")
                        .header(HttpHeaders.AUTHORIZATION, bearer(7L)))
                .andExpect(status().isOk());
        verify(analysisJobQueryService).list(7L, "IN_PROGRESS", "test14", 1, 10);
    }

    @Test
    void listQueryFailureIsNotMaskedAs401() throws Exception {
        when(analysisJobQueryService.list(eq(7L), eq(null), eq(null), eq(0), eq(20)))
                .thenThrow(new DataAccessException("owned jobs query failed") {
                });

        mockMvc.perform(get("/api/analysis-jobs")
                        .param("page", "0")
                        .param("size", "20")
                        .header(HttpHeaders.AUTHORIZATION, bearer(7L)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
    }

    @Test
    void detailOwnedJobReturns200() throws Exception {
        UUID jobId = UUID.randomUUID();
        AnalysisJobDetailResponse response = new AnalysisJobDetailResponse();
        response.setJobId(jobId);
        response.setStatus(AnalysisJob.STATUS_PROCESSING);
        when(analysisJobQueryService.getOwnedJob(7L, jobId)).thenReturn(response);

        mockMvc.perform(get("/api/analysis-jobs/" + jobId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value(jobId.toString()))
                .andExpect(jsonPath("$.status").value("PROCESSING"))
                .andExpect(jsonPath("$.result").value(nullValue()));
    }

    @Test
    void detailOtherUsersJobReturns404() throws Exception {
        UUID jobId = UUID.randomUUID();
        when(analysisJobQueryService.getOwnedJob(7L, jobId))
                .thenThrow(new JobNotFoundException("analysis job not found"));

        mockMvc.perform(get("/api/analysis-jobs/" + jobId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(7L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("JOB_NOT_FOUND"));
    }

    @Test
    void detailCompletedReturnsResultObject() throws Exception {
        UUID jobId = UUID.randomUUID();
        AnalysisJobDetailResponse response = new AnalysisJobDetailResponse();
        response.setJobId(jobId);
        response.setStatus(AnalysisJob.STATUS_COMPLETED);
        AnalysisJobResultPayload result = new AnalysisJobResultPayload();
        result.setIsValid(Boolean.TRUE);
        result.setViolationDetected(Boolean.FALSE);
        result.setResultS3Key("results/out.mp4");
        result.setSummary(JsonMapper.builder().build().readTree("{\"frames\":4}"));
        result.setResultData(JsonMapper.builder().build().readTree("{\"is_valid\":true}"));
        response.setResult(result);
        when(analysisJobQueryService.getOwnedJob(7L, jobId)).thenReturn(response);

        mockMvc.perform(get("/api/analysis-jobs/" + jobId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.isValid").value(true))
                .andExpect(jsonPath("$.result.violationDetected").value(false))
                .andExpect(jsonPath("$.result.resultS3Key").value("results/out.mp4"))
                .andExpect(jsonPath("$.result.summary.frames").value(4))
                .andExpect(jsonPath("$.result.resultData.is_valid").value(true));
    }

    @Test
    void detailFailedReturnsErrorFields() throws Exception {
        UUID jobId = UUID.randomUUID();
        AnalysisJobDetailResponse response = new AnalysisJobDetailResponse();
        response.setJobId(jobId);
        response.setStatus(AnalysisJob.STATUS_FAILED);
        response.setErrorCode("ANALYSIS_FAILED");
        response.setErrorMessage("detector crashed");
        when(analysisJobQueryService.getOwnedJob(7L, jobId)).thenReturn(response);

        mockMvc.perform(get("/api/analysis-jobs/" + jobId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(7L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.errorCode").value("ANALYSIS_FAILED"))
                .andExpect(jsonPath("$.errorMessage").value("detector crashed"))
                .andExpect(jsonPath("$.result").value(nullValue()));
    }

    @Test
    void internalCallbackPathRejectsUserJwt() throws Exception {
        mockMvc.perform(get("/internal/analysis-jobs/summary")
                        .header(HttpHeaders.AUTHORIZATION, bearer(7L)))
                .andExpect(status().isUnauthorized());
        verify(analysisJobQueryService, never()).summarize(any());
    }

    private String bearer(long userId) {
        User user = new User("query-user", "query@example.com", "secret");
        user.setId(userId);
        return "Bearer " + jwtTokenProvider.createAccessToken(user);
    }
}
