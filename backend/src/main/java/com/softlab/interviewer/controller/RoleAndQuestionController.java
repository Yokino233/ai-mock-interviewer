package com.softlab.interviewer.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RoleAndQuestionController {

    private final ObjectMapper objectMapper;

    @Value("${app.knowledge-base-dir:../knowledge-base}")
    private String knowledgeBaseDir;

    public RoleAndQuestionController(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of("status", "UP", "service", "ai-mock-interviewer");
    }

    @GetMapping("/roles")
    public List<Map<String, String>> listRoles() {
        return List.of(
                Map.of("code", "java-backend", "name", "Java 后端开发工程师",
                        "description", "聚焦并发、JVM、Spring、MySQL与高并发架构"),
                Map.of("code", "web-frontend", "name", "Web 前端开发工程师",
                        "description", "聚焦浏览器原理、JS/TS、Vue/React、工程化与性能优化"),
                Map.of("code", "python-algorithm", "name", "Python 算法工程师",
                        "description", "聚焦数据结构、机器学习/深度学习基础与工程落地")
        );
    }

    @GetMapping("/questions")
    public List<Map<String, Object>> listQuestions(
            @RequestParam(defaultValue = "java-backend") String roleCode,
            @RequestParam(required = false) String category) throws IOException {
        Path file = Path.of(knowledgeBaseDir, roleCode, "questions.json").normalize();
        if (!Files.exists(file)) {
            return List.of();
        }
        List<Map<String, Object>> all = objectMapper.readValue(
                Files.readString(file), new TypeReference<>() {});
        if (category == null || category.isBlank()) {
            return all;
        }
        return all.stream()
                .filter(q -> category.equalsIgnoreCase(String.valueOf(q.get("category"))))
                .toList();
    }
}
