package com.softlab.interviewer.controller;

import com.softlab.interviewer.model.ReportResponse;
import com.softlab.interviewer.service.eval.EvaluationReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ReportController {

    private final EvaluationReportService evaluationReportService;

    public ReportController(EvaluationReportService evaluationReportService) {
        this.evaluationReportService = evaluationReportService;
    }

    /**
     * 对齐契约 GET /api/reports/{sessionId}（支持 sessionId=demo 返回演示报告）
     */
    @GetMapping("/reports/{sessionId}")
    public ReportResponse getReport(@PathVariable String sessionId) {
        return evaluationReportService.getReport(sessionId);
    }

    /**
     * 供队员 B 的 GrowthView.vue 获取历史面试成绩与成长趋势折线图数据（同时兼容 /api/reports 与 /api/growth）
     */
    @GetMapping({"/growth", "/reports"})
    public List<Map<String, Object>> getGrowth(@RequestParam(required = false) String roleCode) {
        return evaluationReportService.getGrowthHistory(roleCode);
    }
}
