package com.softlab.interviewer.repository;

import com.softlab.interviewer.entity.InterviewReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterviewReportRepository extends JpaRepository<InterviewReportEntity, String> {
    List<InterviewReportEntity> findAllByOrderByCreatedAtDesc();
    List<InterviewReportEntity> findByRoleCodeOrderByCreatedAtAsc(String roleCode);
    List<InterviewReportEntity> findByUserIdOrderByCreatedAtDesc(String userId);
    List<InterviewReportEntity> findByUserIdAndRoleCodeOrderByCreatedAtAsc(String userId, String roleCode);
}
