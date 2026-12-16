package com.softlab.interviewer.repository;

import com.softlab.interviewer.entity.InterviewSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterviewSessionRepository extends JpaRepository<InterviewSessionEntity, String> {
    List<InterviewSessionEntity> findAllByOrderByCreatedAtDesc();
    List<InterviewSessionEntity> findByUserIdOrderByCreatedAtDesc(String userId);
}
