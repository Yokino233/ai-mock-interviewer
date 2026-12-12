package com.softlab.interviewer.model;

import com.softlab.interviewer.service.eval.VoiceFeatureAnalyzer;

import java.util.List;

/**
 * 严格对齐 docs/00-队友分工与接口契约.md 中 GET /api/reports/{sessionId} 的 JSON 结构。
 */
public record ReportResponse(
        String sessionId,
        String roleCode,
        String roleName,
        String createdAt,
        int overallScore,
        DimensionScores dimensions,
        VoiceFeatureAnalyzer.VoiceMetrics voiceMetrics,
        List<String> strengths,
        List<String> weaknesses,
        List<String> suggestions,
        List<QuestionReview> questionReviews
) {
    public record DimensionScores(
            int technicalAccuracy,
            int knowledgeDepth,
            int logicClarity,
            int communication,
            int roleFit
    ) {
    }

    public record QuestionReview(
            String question,
            String userAnswer,
            int score,
            String feedback,
            List<RagSourceDto> ragSources
    ) {
    }
}
