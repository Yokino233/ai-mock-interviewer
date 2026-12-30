package com.softlab.interviewer.entity;

import jakarta.persistence.*;
import java.time.Instant;

/** Completed start, answer or demo calls. The original request body is never copied here. */
@Entity
@Table(name = "interview_receipt")
public class InterviewReceipt {
    @Id @Column(length = 160)
    private String operationKey;
    @Column(nullable = false, length = 64)
    private String fingerprint;
    @Lob @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String resultJson;
    @Column(nullable = false)
    private Instant createdAt;

    protected InterviewReceipt() {}

    public InterviewReceipt(String key, String fingerprint, String json) {
        this.operationKey = key;
        this.fingerprint = fingerprint;
        this.resultJson = json;
        this.createdAt = Instant.now();
    }

    public String fingerprint() { return fingerprint; }
    public String resultJson() { return resultJson; }
}
