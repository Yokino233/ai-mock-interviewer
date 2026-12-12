package com.softlab.interviewer.controller;

import com.softlab.interviewer.model.QuestionItem;
import com.softlab.interviewer.service.knowledge.KnowledgeBaseService;
import com.softlab.interviewer.service.llm.DashScopeLlmService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class RoleAndQuestionController {

    private final KnowledgeBaseService knowledgeBaseService;
    private final DashScopeLlmService llmService;

    public RoleAndQuestionController(KnowledgeBaseService knowledgeBaseService,
                                     DashScopeLlmService llmService) {
        this.knowledgeBaseService = knowledgeBaseService;
        this.llmService = llmService;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "service", "ai-mock-interviewer",
                "llmConfigured", llmService.isConfigured()
        );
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
    public List<QuestionItem> listQuestions(
            @RequestParam(defaultValue = "java-backend") String roleCode,
            @RequestParam(required = false) String category) {
        return knowledgeBaseService.getQuestions(roleCode, category);
    }
}
