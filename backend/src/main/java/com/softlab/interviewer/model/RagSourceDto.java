package com.softlab.interviewer.model;

public record RagSourceDto(
        String docName,
        String snippet,
        double score
) {
}
