package com.softlab.interviewer.entity;

import jakarta.persistence.*;
import java.time.Instant;

/** Short-lived exclusive claim shared by all server instances using the same database. */
@Entity
@Table(name = "interview_lease")
public class InterviewLease {
    @Id @Column(length = 160)
    private String scopeId;
    @Column(nullable = false, length = 36)
    private String holder;
    @Column(nullable = false)
    private Instant deadline;

    protected InterviewLease() {}

    public InterviewLease(String scopeId, String holder, Instant deadline) {
        this.scopeId = scopeId;
        this.holder = holder;
        this.deadline = deadline;
    }
}
