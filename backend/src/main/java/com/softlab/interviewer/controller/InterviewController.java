package com.softlab.interviewer.controller;

import com.softlab.interviewer.model.InterviewTurnResponse;
import com.softlab.interviewer.model.ReportResponse;
import com.softlab.interviewer.model.SessionSummaryDto;
import com.softlab.interviewer.model.StartInterviewRequest;
import com.softlab.interviewer.model.SubmitAnswerRequest;
import com.softlab.interviewer.service.eval.EvaluationReportService;
import com.softlab.interviewer.service.interview.InterviewOrchestratorService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/interviews")
public class InterviewController {

    private final InterviewOrchestratorService orchestratorService;
    private final EvaluationReportService evaluationReportService;

    public InterviewController(InterviewOrchestratorService orchestratorService,
                               EvaluationReportService evaluationReportService) {
        this.orchestratorService = orchestratorService;
        this.evaluationReportService = evaluationReportService;
    }

    @PostMapping("/start")
    public InterviewTurnResponse start(@RequestBody(required = false) StartInterviewRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return orchestratorService.startInterview(request, key);
    }

    @PostMapping("/{sessionId}/answer")
    public InterviewTurnResponse submitAnswer(@PathVariable String sessionId,
                                              @RequestBody SubmitAnswerRequest request) {
        return orchestratorService.submitAnswer(sessionId, request);
    }

    @PostMapping("/{sessionId}/finish")
    public ReportResponse finish(@PathVariable String sessionId) {
        return evaluationReportService.generateReport(sessionId);
    }

    @GetMapping("/{sessionId}/demo-answer")
    public Map<String, String> demoAnswer(@PathVariable String sessionId,
            @RequestParam(required = false) Integer turnIndex) {
        return Map.of("answer", orchestratorService.generateDemoAnswer(sessionId, turnIndex));
    }

    @GetMapping("/{sessionId}")
    public Map<String, Object> detail(@PathVariable String sessionId) {
        return orchestratorService.getSessionDetail(sessionId);
    }

    @GetMapping
    public List<SessionSummaryDto> list() {
        return orchestratorService.listSessions();
    }
}
