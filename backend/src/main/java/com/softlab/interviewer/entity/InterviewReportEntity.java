package com.softlab.interviewer.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "interview_report")
public class InterviewReportEntity {

    @Id
    @Column(length = 64)
    private String sessionId;

    @Column(length = 64)
    private String userId;

    @Column(nullable = false, length = 32)
    private String roleCode;

    @Column(nullable = false, length = 64)
    private String roleName;

    private int overallScore;
    private int technicalAccuracy;
    private int knowledgeDepth;
    private int logicClarity;
    private int communication;
    private int roleFit;

    @Lob
    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String reportJson;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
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

    public int getOverallScore() {
        return overallScore;
    }

    public void setOverallScore(int overallScore) {
        this.overallScore = overallScore;
    }

    public int getTechnicalAccuracy() {
        return technicalAccuracy;
    }

    public void setTechnicalAccuracy(int technicalAccuracy) {
        this.technicalAccuracy = technicalAccuracy;
    }

    public int getKnowledgeDepth() {
        return knowledgeDepth;
    }

    public void setKnowledgeDepth(int knowledgeDepth) {
        this.knowledgeDepth = knowledgeDepth;
    }

    public int getLogicClarity() {
        return logicClarity;
    }

    public void setLogicClarity(int logicClarity) {
        this.logicClarity = logicClarity;
    }

    public int getCommunication() {
        return communication;
    }

    public void setCommunication(int communication) {
        this.communication = communication;
    }

    public int getRoleFit() {
        return roleFit;
    }

    public void setRoleFit(int roleFit) {
        this.roleFit = roleFit;
    }

    public String getReportJson() {
        return reportJson;
    }

    public void setReportJson(String reportJson) {
        this.reportJson = reportJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
