package com.softlab.interviewer.model;

import java.util.List;

public record RagChunk(
        String id,
        String roleCode,
        String docName,
        String heading,
        String content,
        List<Double> embedding
) {
    public RagChunk withEmbedding(List<Double> vector) {
        return new RagChunk(id, roleCode, docName, heading, content, vector);
    }
}
