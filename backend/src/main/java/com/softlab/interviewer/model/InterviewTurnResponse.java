package com.softlab.interviewer.model;

import java.util.List;

public record InterviewTurnResponse(
        String sessionId,
        String roleCode,
        String roleName,
        String status,
        int turnIndex,
        int currentQuestionIndex,
        int maxQuestions,
        String questionType,
        String interviewerReply,
        String nextQuestion,
        boolean completed,
        List<RagSourceDto> ragSources
) {
}
