package com.softlab.interviewer.controller;

import com.softlab.interviewer.model.RagSourceDto;
import com.softlab.interviewer.service.knowledge.KnowledgeBaseService;
import com.softlab.interviewer.service.knowledge.RagRetrievalService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    private final KnowledgeBaseService knowledgeBaseService;
    private final RagRetrievalService ragRetrievalService;

    public KnowledgeController(KnowledgeBaseService knowledgeBaseService,
                               RagRetrievalService ragRetrievalService) {
        this.knowledgeBaseService = knowledgeBaseService;
        this.ragRetrievalService = ragRetrievalService;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        return knowledgeBaseService.getStats();
    }

    @GetMapping("/search")
    public List<RagSourceDto> search(@RequestParam(defaultValue = "java-backend") String roleCode,
                                     @RequestParam String query,
                                     @RequestParam(defaultValue = "3") int topK) {
        return ragRetrievalService.retrieve(roleCode, query, topK);
    }

    @PostMapping("/reload")
    public Map<String, Object> reload() {
        knowledgeBaseService.reload();
        return knowledgeBaseService.getStats();
    }
}
