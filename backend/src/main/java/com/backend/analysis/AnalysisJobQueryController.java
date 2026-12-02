package com.backend.analysis;

import com.backend.analysis.dto.AnalysisJobDetailResponse;
import com.backend.analysis.dto.AnalysisJobPageResponse;
import com.backend.analysis.dto.AnalysisJobSummaryResponse;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/analysis-jobs")
public class AnalysisJobQueryController {

    private final AnalysisJobQueryService analysisJobQueryService;

    public AnalysisJobQueryController(AnalysisJobQueryService analysisJobQueryService) {
        this.analysisJobQueryService = analysisJobQueryService;
    }

    @GetMapping("/summary")
    public AnalysisJobSummaryResponse summary(Authentication authentication) {
        return analysisJobQueryService.summarize(userId(authentication));
    }

    @GetMapping
    public AnalysisJobPageResponse list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String filename,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication
    ) {
        return analysisJobQueryService.list(userId(authentication), status, filename, page, size);
    }

    @GetMapping("/{jobId}")
    public AnalysisJobDetailResponse detail(@PathVariable UUID jobId, Authentication authentication) {
        return analysisJobQueryService.getOwnedJob(userId(authentication), jobId);
    }

    private Long userId(Authentication authentication) {
        return Long.valueOf(authentication.getPrincipal().toString());
    }
}
