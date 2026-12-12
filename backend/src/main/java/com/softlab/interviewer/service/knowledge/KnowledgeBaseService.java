package com.softlab.interviewer.service.knowledge;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.softlab.interviewer.model.QuestionItem;
import com.softlab.interviewer.model.RagChunk;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * 本地知识库管理服务：负责加载三大岗位的题库 JSON、核心考点 Markdown 切片以及差异化评分权重 rubrics.json。
 */
@Service
public class KnowledgeBaseService {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseService.class);
    private static final List<String> SUPPORTED_ROLES = List.of("java-backend", "web-frontend", "python-algorithm");

    private final ObjectMapper objectMapper;

    @Value("${app.knowledge-base-dir:../knowledge-base}")
    private String configuredDir;

    private final Map<String, List<QuestionItem>> questionsByRole = new ConcurrentHashMap<>();
    private final Map<String, List<RagChunk>> chunksByRole = new ConcurrentHashMap<>();
    private final Map<String, RoleRubric> rubricsByRole = new ConcurrentHashMap<>();

    public record RoleRubric(
            String roleCode,
            String name,
            double technicalAccuracy,
            double knowledgeDepth,
            double logicClarity,
            double communication,
            double roleFit
    ) {
    }

    public KnowledgeBaseService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public synchronized void reload() {
        Path baseDir = resolveBaseDir();
        log.info("Loading local knowledge base from: {}", baseDir.toAbsolutePath());

        loadRubrics(baseDir);

        int totalQuestions = 0;
        int totalChunks = 0;
        for (String roleCode : SUPPORTED_ROLES) {
            List<QuestionItem> questions = loadQuestionsForRole(baseDir, roleCode);
            questionsByRole.put(roleCode, questions);
            totalQuestions += questions.size();

            List<RagChunk> chunks = loadMarkdownChunksForRole(baseDir, roleCode, questions);
            chunksByRole.put(roleCode, chunks);
            totalChunks += chunks.size();
        }
        log.info("Knowledge base loaded: {} questions, {} RAG chunks across {} roles.",
                totalQuestions, totalChunks, SUPPORTED_ROLES.size());
    }

    public Path resolveBaseDir() {
        Path primary = Path.of(configuredDir);
        if (Files.isDirectory(primary)) {
            return primary;
        }
        Path fallback = Path.of("knowledge-base");
        if (Files.isDirectory(fallback)) {
            return fallback;
        }
        return primary;
    }

    public List<QuestionItem> getQuestions(String roleCode, String category) {
        List<QuestionItem> all = questionsByRole.getOrDefault(roleCode, List.of());
        if (category == null || category.isBlank()) {
            return all;
        }
        return all.stream()
                .filter(q -> category.equalsIgnoreCase(q.category()))
                .toList();
    }

    public QuestionItem findQuestionById(String roleCode, String questionId) {
        if (questionId == null) {
            return null;
        }
        return questionsByRole.getOrDefault(roleCode, List.of()).stream()
                .filter(q -> questionId.equals(q.id()))
                .findFirst()
                .orElse(null);
    }

    public List<RagChunk> getChunksForRole(String roleCode) {
        return chunksByRole.getOrDefault(roleCode, List.of());
    }

    public RoleRubric getRubric(String roleCode) {
        return rubricsByRole.getOrDefault(roleCode, new RoleRubric(
                roleCode,
                defaultRoleName(roleCode),
                0.30, 0.25, 0.20, 0.10, 0.15
        ));
    }

    public Map<String, Object> getStats() {
        Map<String, Object> roleStats = new LinkedHashMap<>();
        for (String role : SUPPORTED_ROLES) {
            roleStats.put(role, Map.of(
                    "questions", questionsByRole.getOrDefault(role, List.of()).size(),
                    "ragChunks", chunksByRole.getOrDefault(role, List.of()).size()
            ));
        }
        return Map.of(
                "knowledgeBaseDir", resolveBaseDir().toAbsolutePath().toString(),
                "roles", roleStats
        );
    }

    private void loadRubrics(Path baseDir) {
        Path rubricFile = baseDir.resolve("rubrics.json");
        if (!Files.exists(rubricFile)) {
            log.warn("rubrics.json not found at {}, using defaults.", rubricFile);
            return;
        }
        try {
            JsonNode root = objectMapper.readTree(rubricFile.toFile());
            JsonNode rolesNode = root.path("roles");
            for (String roleCode : SUPPORTED_ROLES) {
                JsonNode roleNode = rolesNode.path(roleCode);
                if (!roleNode.isMissingNode()) {
                    JsonNode w = roleNode.path("weights");
                    rubricsByRole.put(roleCode, new RoleRubric(
                            roleCode,
                            roleNode.path("name").asText(defaultRoleName(roleCode)),
                            w.path("technicalAccuracy").asDouble(0.30),
                            w.path("knowledgeDepth").asDouble(0.25),
                            w.path("logicClarity").asDouble(0.20),
                            w.path("communication").asDouble(0.10),
                            w.path("roleFit").asDouble(0.15)
                    ));
                }
            }
        } catch (IOException e) {
            log.error("Failed to parse rubrics.json", e);
        }
    }

    private List<QuestionItem> loadQuestionsForRole(Path baseDir, String roleCode) {
        Path qFile = baseDir.resolve(roleCode).resolve("questions.json");
        if (!Files.exists(qFile)) {
            return List.of();
        }
        try {
            List<QuestionItem> list = objectMapper.readValue(qFile.toFile(), new TypeReference<>() {});
            return Collections.unmodifiableList(list);
        } catch (IOException e) {
            log.error("Failed to load questions for role {}", roleCode, e);
            return List.of();
        }
    }

    private List<RagChunk> loadMarkdownChunksForRole(Path baseDir, String roleCode, List<QuestionItem> questions) {
        List<RagChunk> chunks = new ArrayList<>();
        Path roleDir = baseDir.resolve(roleCode);
        if (Files.isDirectory(roleDir)) {
            try (Stream<Path> files = Files.list(roleDir)) {
                List<Path> mdFiles = files
                        .filter(p -> p.getFileName().toString().endsWith(".md"))
                        .sorted()
                        .toList();
                for (Path mdFile : mdFiles) {
                    String docName = roleCode + "/" + mdFile.getFileName();
                    String raw = Files.readString(mdFile, StandardCharsets.UTF_8);
                    chunks.addAll(splitMarkdownToChunks(roleCode, docName, raw));
                }
            } catch (IOException e) {
                log.error("Failed to scan markdown files for role {}", roleCode, e);
            }
        }

        // 同时将题库中的核心考点作为结构化知识片段加入索引，提升 RAG 召回覆盖率
        for (QuestionItem q : questions) {
            if (q.keyPoints() != null && !q.keyPoints().isEmpty()) {
                String content = "题目：" + q.title() + "\n参考要点：" + String.join("；", q.keyPoints());
                chunks.add(new RagChunk(
                        "q-" + q.id(),
                        roleCode,
                        roleCode + "/questions.json#" + q.id(),
                        q.title(),
                        content,
                        null
                ));
            }
        }
        return Collections.unmodifiableList(chunks);
    }

    private List<RagChunk> splitMarkdownToChunks(String roleCode, String docName, String markdown) {
        List<RagChunk> result = new ArrayList<>();
        String[] sections = markdown.split("(?=^##\\s+)", -1);
        int idx = 0;
        for (String sec : sections) {
            String trimmed = sec.trim();
            if (trimmed.length() < 20) {
                continue;
            }
            String firstLine = trimmed.lines().findFirst().orElse(docName).replaceAll("^#+\\s*", "").trim();
            result.add(new RagChunk(
                    docName + "#sec-" + idx,
                    roleCode,
                    docName,
                    firstLine,
                    trimmed,
                    null
            ));
            idx++;
        }
        if (result.isEmpty() && !markdown.isBlank()) {
            result.add(new RagChunk(docName + "#sec-0", roleCode, docName, docName, markdown.trim(), null));
        }
        return result;
    }

    private String defaultRoleName(String roleCode) {
        return switch (roleCode) {
            case "java-backend" -> "Java 后端开发工程师";
            case "web-frontend" -> "Web 前端开发工程师";
            case "python-algorithm" -> "Python 算法工程师";
            default -> roleCode;
        };
    }
}
