package com.softlab.interviewer.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "interview_session")
public class InterviewSessionEntity {

    @Id
    @Column(length = 64)
    private String id;

    @Column(length = 64)
    private String userId;

    @Column(nullable = false, length = 32)
    private String roleCode;

    @Column(nullable = false, length = 64)
    private String roleName;

    @Column(nullable = false, length = 16)
    private String difficulty;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String resumeText;

    @Column(nullable = false, length = 24)
    private String status;

    private int currentQuestionIndex;

    private int followUpCountOnCurrent;

    private int maxQuestions;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String questionIdsJson;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime completedAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getRoleCode() {
        return roleCode;
    }

    public void setRoleCode(String roleCode) {
        this.roleCode = roleCode;
    }

    public String getRoleName() {
        return roleName;
    }

    public void setRoleName(String roleName) {
        this.roleName = roleName;
    }

    public String getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(String difficulty) {
        this.difficulty = difficulty;
    }

    public String getResumeText() {
        return resumeText;
    }

    public void setResumeText(String resumeText) {
        this.resumeText = resumeText;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getCurrentQuestionIndex() {
        return currentQuestionIndex;
    }

    public void setCurrentQuestionIndex(int currentQuestionIndex) {
        this.currentQuestionIndex = currentQuestionIndex;
    }

    public int getFollowUpCountOnCurrent() {
        return followUpCountOnCurrent;
    }

    public void setFollowUpCountOnCurrent(int followUpCountOnCurrent) {
        this.followUpCountOnCurrent = followUpCountOnCurrent;
    }

    public int getMaxQuestions() {
        return maxQuestions;
    }

    public void setMaxQuestions(int maxQuestions) {
        this.maxQuestions = maxQuestions;
    }

    public String getQuestionIdsJson() {
        return questionIdsJson;
    }

    public void setQuestionIdsJson(String questionIdsJson) {
        this.questionIdsJson = questionIdsJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }
}
