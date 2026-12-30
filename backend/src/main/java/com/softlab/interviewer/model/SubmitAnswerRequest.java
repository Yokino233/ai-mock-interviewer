package com.softlab.interviewer.model;

import com.softlab.interviewer.service.eval.VoiceFeatureAnalyzer;

import java.util.List;

public record SubmitAnswerRequest(
        String answerText,
        String answerMode,
        Long audioDurationMs,
        List<VoiceFeatureAnalyzer.WordToken> wordTokens,
        Integer turnIndex
) {
}
