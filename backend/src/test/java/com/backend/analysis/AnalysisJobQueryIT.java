package com.backend.analysis;

import com.backend.analysis.dto.AnalysisJobListRow;
import com.backend.auth.jwt.JwtTokenProvider;
import com.backend.user.User;
import com.backend.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.analysis.scheduler.enabled=false")
class AnalysisJobQueryIT {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AnalysisJobRepository analysisJobRepository;

    @Autowired
    private AnalysisResultRepository analysisResultRepository;

    @Test
    void findOwnedJobsRunsAgainstConfiguredDatabase() {
        Page<?> page = analysisJobRepository.findOwnedJobs(
                9L,
                List.of(
                        AnalysisJob.STATUS_PENDING,
                        AnalysisJob.STATUS_PROCESSING,
                        AnalysisJob.STATUS_COMPLETED,
                        AnalysisJob.STATUS_FAILED
                ),
                null,
                PageRequest.of(0, 20)
        );
        assertNotNull(page);
        assertNotNull(page.getContent());
    }

    @Test
    void listWithJwtReturns200FromConfiguredDatabase() throws Exception {
        long userId = ownedUserId();
        mockMvc.perform(get("/api/analysis-jobs")
                        .param("page", "0")
                        .param("size", "20")
                        .header(HttpHeaders.AUTHORIZATION, bearer(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.content[?(@.originalFilename=='completed.MOV')].isValid")
                        .value(hasItem(true)))
                .andExpect(jsonPath("$.content[?(@.originalFilename=='other-user.MOV')]").isEmpty());
    }

    @Test
    void listPendingWithJwtReturns200FromConfiguredDatabase() throws Exception {
        listByStatus("PENDING").andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void listProcessingWithJwtReturns200FromConfiguredDatabase() throws Exception {
        listByStatus("PROCESSING").andExpect(status().isOk()).andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void listCompletedFlagsMatchProjectedColumns() throws Exception {
        long userId = ownedUserId();
        ResultActions response = listByStatus("COMPLETED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content[?(@.originalFilename=='completed.MOV')].isValid")
                        .value(hasItem(true)))
                .andExpect(jsonPath("$.content[?(@.originalFilename=='completed.MOV')].violationDetected")
                        .value(hasItem(true)))
                .andExpect(jsonPath("$.content[?(@.originalFilename=='completed-no-result.MOV')].status")
                        .value(hasItem("COMPLETED")))
                .andExpect(jsonPath("$.content[?(@.originalFilename=='other-user.MOV')]").isEmpty());
        Page<AnalysisJobListRow> completed = analysisJobRepository.findOwnedJobs(
                userId,
                List.of(AnalysisJob.STATUS_COMPLETED),
                "",
                PageRequest.of(0, 100)
        );
        List<UUID> jobIds = completed.getContent().stream().map(AnalysisJobListRow::getJobId).toList();
        assertFalse(jobIds.isEmpty(), "query_owner must have COMPLETED jobs");
        List<AnalysisResultListFlags> flags = analysisResultRepository.findListFlagsByAnalysisJobIdIn(jobIds);
        assertFalse(flags.isEmpty(), "COMPLETED seed must include analysis_results");
        for (AnalysisResultListFlags flag : flags) {
            response.andExpect(jsonPath("$.content[?(@.jobId=='" + flag.getAnalysisJobId() + "')].isValid")
                    .value(hasItem(flag.getIsValid())));
            response.andExpect(jsonPath("$.content[?(@.jobId=='" + flag.getAnalysisJobId() + "')].violationDetected")
                    .value(hasItem(flag.getViolationDetected())));
        }
    }

    @Test
    void detailOwnedCompletedJobReturnsResultWithoutListingOtherUsers() throws Exception {
        UUID completedWithResult = UUID.fromString("20000000-0000-4000-8000-000000000003");
        UUID completedWithoutResult = UUID.fromString("20000000-0000-4000-8000-000000000004");
        UUID otherUserJob = UUID.fromString("20000000-0000-4000-8000-000000000006");
        mockMvc.perform(get("/api/analysis-jobs/" + completedWithResult)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownedUserId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value(completedWithResult.toString()))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.result.isValid").value(true))
                .andExpect(jsonPath("$.result.violationDetected").value(true))
                .andExpect(jsonPath("$.result.resultData.status").value("COMPLETED"));
        mockMvc.perform(get("/api/analysis-jobs/" + completedWithoutResult)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownedUserId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.result").value(nullValue()));
        mockMvc.perform(get("/api/analysis-jobs/" + otherUserJob)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownedUserId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("JOB_NOT_FOUND"));
    }

    private ResultActions listByStatus(String status) throws Exception {
        return mockMvc.perform(get("/api/analysis-jobs")
                .param("status", status)
                .header(HttpHeaders.AUTHORIZATION, bearer(ownedUserId())));
    }

    private long ownedUserId() {
        return userRepository.findByEmailIgnoreCase("query_owner@example.com")
                .map(User::getId)
                .orElseThrow(() -> new IllegalStateException("query_owner@example.com must exist in local PostgreSQL"));
    }

    private String bearer(long userId) {
        User user = new User("query-it", "query-it@example.com", "secret");
        user.setId(userId);
        return "Bearer " + jwtTokenProvider.createAccessToken(user);
    }
}
