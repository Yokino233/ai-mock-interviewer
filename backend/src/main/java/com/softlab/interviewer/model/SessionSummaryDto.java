package com.softlab.interviewer.model;

import java.time.LocalDateTime;

/**
 * 面试会话列表摘要 DTO（避免直接暴露 JPA 实体中的 userId、questionIdsJson 等内部字段，主键对齐 sessionId 契约）。
 */
public record SessionSummaryDto(
        String sessionId,
        String roleCode,
        String roleName,
        String difficulty,
        String status,
        int currentQuestionIndex,
        int maxQuestions,
        LocalDateTime createdAt,
        LocalDateTime completedAt
) {
}
