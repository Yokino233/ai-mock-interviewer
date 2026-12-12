package com.softlab.interviewer.repository;

import com.softlab.interviewer.entity.InterviewTurnEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterviewTurnRepository extends JpaRepository<InterviewTurnEntity, Long> {
    List<InterviewTurnEntity> findBySessionIdOrderByTurnIndexAsc(String sessionId);
}
