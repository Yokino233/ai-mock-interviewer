package com.softlab.interviewer.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "interview_turn", indexes = {
        @Index(name = "idx_turn_session_id", columnList = "sessionId")
})
public class InterviewTurnEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String sessionId;

    private int turnIndex;

    @Column(length = 64)
    private String questionId;

    @Column(nullable = false, length = 24)
    private String questionType;

    @Lob
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String questionText;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String userAnswer;

    @Column(length = 16)
    private String answerMode;

    private long audioDurationMs;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String wordTokensJson;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String ragSourcesJson;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime answeredAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public int getTurnIndex() {
        return turnIndex;
    }

    public void setTurnIndex(int turnIndex) {
        this.turnIndex = turnIndex;
    }

    public String getQuestionId() {
        return questionId;
    }

    public void setQuestionId(String questionId) {
        this.questionId = questionId;
    }

    public String getQuestionType() {
        return questionType;
    }

    public void setQuestionType(String questionType) {
        this.questionType = questionType;
    }

    public String getQuestionText() {
        return questionText;
    }

    public void setQuestionText(String questionText) {
        this.questionText = questionText;
    }

    public String getUserAnswer() {
        return userAnswer;
    }

    public void setUserAnswer(String userAnswer) {
        this.userAnswer = userAnswer;
    }

    public String getAnswerMode() {
        return answerMode;
    }

    public void setAnswerMode(String answerMode) {
        this.answerMode = answerMode;
    }

    public long getAudioDurationMs() {
        return audioDurationMs;
    }

    public void setAudioDurationMs(long audioDurationMs) {
        this.audioDurationMs = audioDurationMs;
    }

    public String getWordTokensJson() {
        return wordTokensJson;
    }

    public void setWordTokensJson(String wordTokensJson) {
        this.wordTokensJson = wordTokensJson;
    }

    public String getRagSourcesJson() {
        return ragSourcesJson;
    }

    public void setRagSourcesJson(String ragSourcesJson) {
        this.ragSourcesJson = ragSourcesJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getAnsweredAt() {
        return answeredAt;
    }

    public void setAnsweredAt(LocalDateTime answeredAt) {
        this.answeredAt = answeredAt;
    }
}
