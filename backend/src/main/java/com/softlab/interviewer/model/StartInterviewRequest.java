package com.softlab.interviewer.model;

public record StartInterviewRequest(
        String roleCode,
        String difficulty,
        Integer maxQuestions,
        String resumeText
) {
}
