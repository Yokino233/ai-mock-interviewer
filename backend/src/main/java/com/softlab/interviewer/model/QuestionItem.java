package com.softlab.interviewer.model;

import java.util.List;

public record QuestionItem(
        String id,
        String roleCode,
        String category,
        String difficulty,
        String title,
        List<String> keyPoints,
        List<String> followUps
) {
}
