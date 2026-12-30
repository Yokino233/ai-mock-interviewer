package com.softlab.interviewer.service.eval;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.softlab.interviewer.service.traffic.TrafficPolicy;
import com.softlab.interviewer.service.idempotency.InterviewOperations;
import com.softlab.interviewer.service.idempotency.InterviewOperations.Prepared;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.softlab.interviewer.entity.InterviewReportEntity;
import com.softlab.interviewer.entity.InterviewSessionEntity;
import com.softlab.interviewer.entity.InterviewTurnEntity;
import com.softlab.interviewer.model.QuestionItem;
import com.softlab.interviewer.model.RagSourceDto;
import com.softlab.interviewer.model.ReportResponse;
import com.softlab.interviewer.repository.InterviewReportRepository;
import com.softlab.interviewer.repository.InterviewSessionRepository;
import com.softlab.interviewer.repository.InterviewTurnRepository;
import com.softlab.interviewer.service.auth.AuthContext;
import com.softlab.interviewer.service.knowledge.KnowledgeBaseService;
import com.softlab.interviewer.service.llm.DashScopeLlmService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 多维度面试评估报告服务：
 * 1. 聚合本场所有轮次的对话与 RAG 命中考点；
 * 2. 调用 VoiceFeatureAnalyzer 计算语速、长停顿与口头禅指标；
 * 3. 调用 DashScope (qwen-max) 生成五维评分与逐题复盘，并按 rubrics.json 岗位差异化权重计算总分；
 * 4. 未配置 Key 或网络异常时自动启用本地差异化启发式评估引擎兜底。
 */
@Service
public class EvaluationReportService {

    private static final Logger log = LoggerFactory.getLogger(EvaluationReportService.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final InterviewSessionRepository sessionRepository;
    private final InterviewTurnRepository turnRepository;
    private final InterviewReportRepository reportRepository;
    private final KnowledgeBaseService knowledgeBaseService;
    private final VoiceFeatureAnalyzer voiceFeatureAnalyzer;
    private final DashScopeLlmService llmService;
    private final ObjectMapper objectMapper;
    private final InterviewOperations operations;
    private final TrafficPolicy policy;

    public EvaluationReportService(InterviewSessionRepository sessionRepository,
                                   InterviewTurnRepository turnRepository,
                                   InterviewReportRepository reportRepository,
                                   KnowledgeBaseService knowledgeBaseService,
                                   VoiceFeatureAnalyzer voiceFeatureAnalyzer,
                                   DashScopeLlmService llmService,
                                   ObjectMapper objectMapper,
                                   InterviewOperations operations, TrafficPolicy policy) {
        this.policy = policy;
        this.operations = operations;
        this.sessionRepository = sessionRepository;
        this.turnRepository = turnRepository;
        this.reportRepository = reportRepository;
        this.knowledgeBaseService = knowledgeBaseService;
        this.voiceFeatureAnalyzer = voiceFeatureAnalyzer;
        this.llmService = llmService;
        this.objectMapper = objectMapper;
    }

    public ReportResponse generateReport(String sessionId) {
        InterviewSessionEntity session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("面试会话不存在: " + sessionId));
        String owner = session.getUserId();
        String currentUser = AuthContext.getCurrentUserId();
        if (owner != null && !owner.isBlank() && !owner.equals(currentUser)) {
            throw new IllegalArgumentException("无权操作其他用户的面试会话");
        }

        String id = session.getId();
        return operations.execute("session:" + id, () -> cachedReport(id), () -> prepareReport(id));
    }

    private Prepared<ReportResponse> prepareReport(String sessionId) {
        InterviewSessionEntity session = sessionRepository.findById(sessionId).orElseThrow();
        if (!"COMPLETED".equals(session.getStatus())) {
            session.setStatus("COMPLETED");
            session.setCompletedAt(LocalDateTime.now());
        }

        List<InterviewTurnEntity> answeredTurns = turnRepository.findBySessionIdOrderByTurnIndexAsc(sessionId).stream()
                .filter(t -> t.getUserAnswer() != null && !t.getUserAnswer().isBlank())
                .toList();

        if (!answeredTurns.isEmpty() && llmService.isConfigured()) policy.admit();
        VoiceFeatureAnalyzer.VoiceMetrics voiceMetrics = aggregateVoiceMetrics(answeredTurns);
        KnowledgeBaseService.RoleRubric rubric = knowledgeBaseService.getRubric(session.getRoleCode());

        ReportResponse report = tryEvaluateWithLlm(session, answeredTurns, voiceMetrics, rubric)
                .orElseGet(() -> buildHeuristicReport(session, answeredTurns, voiceMetrics, rubric));

        return new Prepared<>(report, () -> {
            sessionRepository.save(session);
            persistReport(session, report);
        });
    }

    public ReportResponse getReport(String sessionId) {
        if ("demo".equalsIgnoreCase(sessionId)) {
            return buildDemoReport();
        }
        return generateReport(sessionId);
    }

    private Optional<ReportResponse> cachedReport(String sessionId) {
        var cached = policy.readReport(sessionId);
        if (cached.isPresent()) {
            try {
                var value = objectMapper.readValue(cached.get(), ReportResponse.class);
                if (value != null && sessionId.equals(value.sessionId())) return Optional.of(value);
            } catch (JsonProcessingException malformed) {
                log.warn("Invalid cached report; using database");
            }
        }
        Optional<InterviewReportEntity> existing = reportRepository.findById(sessionId);
        if (existing.isPresent()) {
            String owner = existing.get().getUserId();
            String currentUser = AuthContext.getCurrentUserId();
            if (owner != null && !owner.isBlank() && !owner.equals(currentUser)) {
                throw new IllegalArgumentException("无权查看其他用户的评估报告");
            }
            try {
                var value = objectMapper.readValue(existing.get().getReportJson(), ReportResponse.class);
                policy.rememberReport(sessionId, existing.get().getReportJson());
                return Optional.of(value);
            } catch (JsonProcessingException e) {
                log.warn("Failed to deserialize cached report for {}, regenerating.", sessionId, e);
            }
        }
        return Optional.empty();
    }

    public List<Map<String, Object>> getGrowthHistory(String roleCode) {
        String userId = AuthContext.getCurrentUserId();
        List<InterviewReportEntity> reports = (roleCode == null || roleCode.isBlank())
                ? reportRepository.findByUserIdOrderByCreatedAtDesc(userId)
                : reportRepository.findByUserIdAndRoleCodeOrderByCreatedAtAsc(userId, roleCode);

        List<Map<String, Object>> history = new ArrayList<>();
        for (InterviewReportEntity r : reports) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("sessionId", r.getSessionId());
            item.put("roleCode", r.getRoleCode());
            item.put("roleName", r.getRoleName());
            item.put("createdAt", r.getCreatedAt().format(TIME_FMT));
            item.put("overallScore", r.getOverallScore());
            item.put("dimensions", Map.of(
                    "technicalAccuracy", r.getTechnicalAccuracy(),
                    "knowledgeDepth", r.getKnowledgeDepth(),
                    "logicClarity", r.getLogicClarity(),
                    "communication", r.getCommunication(),
                    "roleFit", r.getRoleFit()
            ));
            history.add(item);
        }
        return history;
    }

    private Optional<ReportResponse> tryEvaluateWithLlm(InterviewSessionEntity session,
                                                        List<InterviewTurnEntity> turns,
                                                        VoiceFeatureAnalyzer.VoiceMetrics voiceMetrics,
                                                        KnowledgeBaseService.RoleRubric rubric) {
        if (!llmService.isConfigured() || turns.isEmpty()) {
            return Optional.empty();
        }

        StringBuilder transcript = new StringBuilder();
        for (InterviewTurnEntity t : turns) {
            transcript.append(String.format("【第%d轮-%s】\n面试官问题：%s\n候选人回答：%s\n",
                    t.getTurnIndex(), t.getQuestionType(), t.getQuestionText(), t.getUserAnswer()));
            List<RagSourceDto> sources = parseRagSources(t.getRagSourcesJson());
            if (!sources.isEmpty()) {
                transcript.append("本地知识库参考考点：\n");
                for (RagSourceDto s : sources) {
                    transcript.append(" - [").append(s.docName()).append("] ").append(s.snippet()).append("\n");
                }
            }
            transcript.append("\n");
        }

        String systemPrompt = """
                你是一位资深技术面试官与人才评估专家。请严格根据候选人的多轮面试记录、本地知识库考点及语音表达数据，输出客观、有区分度、可执行的 JSON 评估报告。
                评分必须拉开差距：敷衍或明显错误的回答给 35-55 分，一般但有遗漏的回答给 60-78 分，准确深入且有条理的回答给 80-95 分。
                仅输出纯 JSON，不要包含 Markdown 代码块或任何额外解释。JSON 格式必须严格如下：
                {
                  "dimensions": {
                    "technicalAccuracy": 0-100整数,
                    "knowledgeDepth": 0-100整数,
                    "logicClarity": 0-100整数,
                    "communication": 0-100整数,
                    "roleFit": 0-100整数
                  },
                  "strengths": ["优势1", "优势2"],
                  "weaknesses": ["不足1", "不足2"],
                  "suggestions": ["针对性提升建议1（尽量引用本地知识库文档名）", "建议2"],
                  "questionReviews": [
                    { "score": 0-100整数, "feedback": "逐题点评与改进方向" }
                  ]
                }
                """;

        String userPrompt = String.format(
                "目标岗位：%s（%s）\n难度：%s\n语音表现统计：总时长%d秒，语速%d字/分，长停顿%d次，口头禅%d次（%s）\n\n面试完整记录：\n%s",
                session.getRoleName(), session.getRoleCode(), session.getDifficulty(),
                voiceMetrics.totalDurationSec(), voiceMetrics.speechRateCharsPerMin(),
                voiceMetrics.longPauseCount(), voiceMetrics.fillerWordCount(),
                voiceMetrics.fluencySummary(), transcript
        );

        for (int attempt = 1; attempt <= 2; attempt++) {
            Optional<String> rawOpt = llmService.evaluateJson(systemPrompt, userPrompt);
            if (rawOpt.isEmpty()) {
                return Optional.empty();
            }

            try {
                String cleaned = stripCodeFence(rawOpt.get());
                JsonNode root = objectMapper.readTree(cleaned);
                if (!root.isObject() || !root.path("dimensions").isObject()) {
                    throw new IllegalArgumentException("LLM 返回 JSON 缺少 dimensions 对象");
                }
                JsonNode dim = root.path("dimensions");

                ReportResponse.DimensionScores scores = new ReportResponse.DimensionScores(
                        clampScore(dim.path("technicalAccuracy").asInt(70)),
                        clampScore(dim.path("knowledgeDepth").asInt(68)),
                        clampScore(dim.path("logicClarity").asInt(72)),
                        clampScore(dim.path("communication").asInt(75)),
                        clampScore(dim.path("roleFit").asInt(70))
                );
                int overall = computeWeightedOverall(scores, rubric);

                List<ReportResponse.QuestionReview> reviews = new ArrayList<>();
                JsonNode reviewArr = root.path("questionReviews");
                for (int i = 0; i < turns.size(); i++) {
                    InterviewTurnEntity t = turns.get(i);
                    JsonNode rNode = (reviewArr.isArray() && i < reviewArr.size()) ? reviewArr.get(i) : null;
                    int qScore = rNode != null ? clampScore(rNode.path("score").asInt(overall)) : overall;
                    String feedback = rNode != null && !rNode.path("feedback").asText().isBlank()
                            ? rNode.path("feedback").asText()
                            : "回答切题，建议结合底层原理与工程实践进一步展开。";
                    reviews.add(new ReportResponse.QuestionReview(
                            t.getQuestionText(),
                            t.getUserAnswer(),
                            qScore,
                            feedback,
                            parseRagSources(t.getRagSourcesJson())
                    ));
                }

                return Optional.of(new ReportResponse(
                        session.getId(),
                        session.getRoleCode(),
                        session.getRoleName(),
                        LocalDateTime.now().format(TIME_FMT),
                        overall,
                        scores,
                        voiceMetrics,
                        readStringList(root.path("strengths"), List.of("具备基本的岗位知识框架，能够围绕问题作答。")),
                        readStringList(root.path("weaknesses"), List.of("部分深层追问细节仍有补充空间。")),
                        readStringList(root.path("suggestions"), List.of("建议结合本地知识库核心考点逐项复盘并加强结构化表达。")),
                        reviews
                ));
            } catch (Exception e) {
                log.warn("Failed to parse LLM evaluation JSON on attempt {}/2: {}", attempt, e.getMessage());
            }
        }
        return Optional.empty();
    }

    private ReportResponse buildHeuristicReport(InterviewSessionEntity session,
                                                List<InterviewTurnEntity> turns,
                                                VoiceFeatureAnalyzer.VoiceMetrics voiceMetrics,
                                                KnowledgeBaseService.RoleRubric rubric) {
        List<ReportResponse.QuestionReview> reviews = new ArrayList<>();
        int sumTech = 0;
        int sumDepth = 0;
        int sumLogic = 0;

        for (InterviewTurnEntity turn : turns) {
            String answer = turn.getUserAnswer() == null ? "" : turn.getUserAnswer().trim();
            List<RagSourceDto> ragSources = parseRagSources(turn.getRagSourcesJson());
            QuestionItem qItem = knowledgeBaseService.findQuestionById(session.getRoleCode(), turn.getQuestionId());

            int len = answer.length();
            int keyPointHits = 0;
            int totalKeyPoints = 0;
            if (qItem != null && qItem.keyPoints() != null) {
                totalKeyPoints = qItem.keyPoints().size();
                for (String kp : qItem.keyPoints()) {
                    if (matchesKeyPoint(answer, kp)) {
                        keyPointHits++;
                    }
                }
            }

            int baseScore;
            if (len < 15) {
                baseScore = 42;
            } else if (len < 45) {
                baseScore = 62;
            } else if (len < 100) {
                baseScore = 74;
            } else {
                baseScore = 82;
            }

            int kpBonus = totalKeyPoints > 0 ? (int) Math.round((double) keyPointHits / totalKeyPoints * 16) : 6;
            boolean hasStructure = answer.contains("首先") || answer.contains("其次")
                    || answer.contains("第一") || answer.contains("1.") || answer.contains("因为");
            int logicBonus = hasStructure ? 6 : 0;

            int qScore = clampScore(baseScore + kpBonus + logicBonus);
            sumTech += qScore;
            sumDepth += clampScore(qScore - (len < 60 ? 6 : 2));
            sumLogic += clampScore(baseScore + logicBonus + (len >= 50 ? 6 : -4));

            String feedback = qScore >= 82
                    ? "回答要点覆盖较完整，逻辑较清晰，建议继续补充线上真实权衡与边界条件。"
                    : (qScore >= 65
                    ? "回答方向正确，但对核心原理与细节展开不够充分，可结合下方本地知识库考点查漏补缺。"
                    : "回答过于简略或遗漏核心考点，建议先梳理基础概念，再用“总-分-举例”结构重新组织表达。");

            reviews.add(new ReportResponse.QuestionReview(
                    turn.getQuestionText(),
                    answer,
                    qScore,
                    feedback,
                    ragSources
            ));
        }

        int count = Math.max(1, turns.size());
        int tech = turns.isEmpty() ? 50 : clampScore(sumTech / count);
        int depth = turns.isEmpty() ? 48 : clampScore(sumDepth / count);
        int logic = turns.isEmpty() ? 52 : clampScore(sumLogic / count);
        int commPenalty = voiceMetrics.longPauseCount() * 3 + Math.min(12, voiceMetrics.fillerWordCount() * 2);
        int comm = clampScore((turns.isEmpty() ? 60 : Math.max(60, logic + 4)) - commPenalty);
        int roleFit = clampScore((int) Math.round(tech * 0.55 + depth * 0.45));

        ReportResponse.DimensionScores scores = new ReportResponse.DimensionScores(tech, depth, logic, comm, roleFit);
        int overall = computeWeightedOverall(scores, rubric);

        List<String> strengths = new ArrayList<>();
        if (tech >= 78) strengths.add("对 " + session.getRoleName() + " 的核心技术概念掌握较扎实。");
        if (logic >= 78) strengths.add("回答具备一定的条理性和结构化表达意识。");
        if (strengths.isEmpty()) strengths.add("能够积极完成全流程模拟面试并尝试正面回应问题。");

        List<String> weaknesses = new ArrayList<>();
        if (depth < 78) weaknesses.add("在底层机制、边界场景与追问环节的展开深度仍有明显提升空间。");
        if (voiceMetrics.longPauseCount() >= 2 || voiceMetrics.fillerWordCount() >= 3) {
            weaknesses.add("口语表达存在停顿或口头禅偏多现象，影响面试流畅度。");
        }
        if (weaknesses.isEmpty()) weaknesses.add("可进一步量化项目成果与系统性能指标，增强说服力。");

        List<String> suggestions = List.of(
                "重点复盘本地知识库 " + session.getRoleCode() + "/ 目录下的核心考点文档，补齐追问盲区。",
                "回答项目与场景题时坚持使用 STAR 法则（背景-任务-行动-量化结果），并控制单题在 1.5–2 分钟内。"
        );

        return new ReportResponse(
                session.getId(),
                session.getRoleCode(),
                session.getRoleName(),
                LocalDateTime.now().format(TIME_FMT),
                overall,
                scores,
                voiceMetrics,
                strengths,
                weaknesses,
                suggestions,
                reviews
        );
    }

    private VoiceFeatureAnalyzer.VoiceMetrics aggregateVoiceMetrics(List<InterviewTurnEntity> turns) {
        List<VoiceFeatureAnalyzer.WordToken> allTokens = new ArrayList<>();
        long totalDurationMs = 0L;
        long offsetMs = 0L;

        for (InterviewTurnEntity t : turns) {
            long dur = Math.max(0L, t.getAudioDurationMs());
            totalDurationMs += dur;
            long maxEndInTurn = 0L;
            if (t.getWordTokensJson() != null && !t.getWordTokensJson().isBlank()) {
                try {
                    List<VoiceFeatureAnalyzer.WordToken> turnTokens = objectMapper.readValue(
                            t.getWordTokensJson(), new TypeReference<>() {});
                    for (VoiceFeatureAnalyzer.WordToken tk : turnTokens) {
                        allTokens.add(new VoiceFeatureAnalyzer.WordToken(
                                tk.text(), tk.beginTimeMs() + offsetMs, tk.endTimeMs() + offsetMs));
                        maxEndInTurn = Math.max(maxEndInTurn, tk.endTimeMs());
                    }
                } catch (Exception e) {
                    log.debug("Skipping malformed wordTokensJson on turn {}", t.getId());
                }
            }
            // 按本轮最后一个词的实际结束时间 + 500ms 衔接下一轮，避免把切题间隙误算为长停顿
            if (maxEndInTurn > 0) {
                offsetMs += maxEndInTurn + 500L;
            }
        }

        if (allTokens.isEmpty()) {
            return new VoiceFeatureAnalyzer.VoiceMetrics(
                    (int) Math.round(totalDurationMs / 1000.0),
                    0, 0, 0L, 0, Map.of(),
                    "本场主要使用文字模式作答，未采集到语音词级时间戳。"
            );
        }
        return voiceFeatureAnalyzer.analyze(allTokens, Math.max(1000L, totalDurationMs));
    }

    private int computeWeightedOverall(ReportResponse.DimensionScores d, KnowledgeBaseService.RoleRubric r) {
        double raw = d.technicalAccuracy() * r.technicalAccuracy()
                + d.knowledgeDepth() * r.knowledgeDepth()
                + d.logicClarity() * r.logicClarity()
                + d.communication() * r.communication()
                + d.roleFit() * r.roleFit();
        return clampScore((int) Math.round(raw));
    }

    private void persistReport(InterviewSessionEntity session, ReportResponse report) {
        try {
            InterviewReportEntity entity = new InterviewReportEntity();
            entity.setSessionId(session.getId());
            entity.setUserId(session.getUserId() != null ? session.getUserId() : AuthContext.getCurrentUserId());
            entity.setRoleCode(session.getRoleCode());
            entity.setRoleName(session.getRoleName());
            entity.setOverallScore(report.overallScore());
            entity.setTechnicalAccuracy(report.dimensions().technicalAccuracy());
            entity.setKnowledgeDepth(report.dimensions().knowledgeDepth());
            entity.setLogicClarity(report.dimensions().logicClarity());
            entity.setCommunication(report.dimensions().communication());
            entity.setRoleFit(report.dimensions().roleFit());
            entity.setReportJson(objectMapper.writeValueAsString(report));
            entity.setCreatedAt(LocalDateTime.now());
            reportRepository.save(entity);
        } catch (Exception e) {
            throw new IllegalStateException("报告保存失败，请稍后重试。", e);
        }
    }

    private List<RagSourceDto> parseRagSources(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private boolean matchesKeyPoint(String answer, String keyPoint) {
        if (answer.isBlank() || keyPoint == null || keyPoint.isBlank()) {
            return false;
        }
        String lowerAns = answer.toLowerCase();
        String lowerKp = keyPoint.toLowerCase();
        String[] segments = lowerKp.split("[\\s、，,。/（）()]+");
        int hits = 0;
        for (String seg : segments) {
            if (seg.length() >= 2 && lowerAns.contains(seg)) {
                hits++;
            }
        }
        return hits >= 1;
    }

    private String stripCodeFence(String text) {
        String s = text.trim();
        if (s.startsWith("```")) {
            int firstNewline = s.indexOf('\n');
            if (firstNewline > 0) {
                s = s.substring(firstNewline + 1);
            }
            if (s.endsWith("```")) {
                s = s.substring(0, s.length() - 3);
            }
        }
        return s.trim();
    }

    private List<String> readStringList(JsonNode node, List<String> fallback) {
        if (node == null || !node.isArray() || node.isEmpty()) {
            return fallback;
        }
        List<String> list = new ArrayList<>();
        node.forEach(item -> {
            String val = item.asText("").trim();
            if (!val.isBlank()) {
                list.add(val);
            }
        });
        return list.isEmpty() ? fallback : list;
    }

    private int clampScore(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private ReportResponse buildDemoReport() {
        return new ReportResponse(
                "sess-demo-001",
                "java-backend",
                "Java 后端开发工程师",
                LocalDateTime.now().format(TIME_FMT),
                84,
                new ReportResponse.DimensionScores(86, 80, 85, 82, 87),
                new VoiceFeatureAnalyzer.VoiceMetrics(
                        195, 218, 3, 2600L, 5,
                        Map.of("然后", 3, "嗯", 2),
                        "语速适中（218字/分钟），但在追问扩容细节时出现3次超过2秒的长停顿。"
                ),
                List.of(
                        "对 JDK 1.8 ConcurrentHashMap 的锁粒度优化理解准确，能清晰对比分段锁差异。",
                        "回答结构具有总-分条理。"
                ),
                List.of("在分布式场景追问中缺少对一致性权衡（CAP/最终一致性）的定量分析。"),
                List.of(
                        "建议复习《本地知识库：java-backend/01-concurrency-core.md》关于高并发扩容与锁升级的内容。",
                        "尝试使用 STAR 法则压缩项目背景介绍，减少“然后”等口头禅。"
                ),
                List.of(new ReportResponse.QuestionReview(
                        "请说说 ConcurrentHashMap 在 JDK 1.8 中的线程安全实现原理。",
                        "它底层是数组加链表加红黑树，用 CAS 和 synchronized 锁住桶的头节点...",
                        88,
                        "核心机制准确，若能补充扩容协助机制（transfer）会更完整。",
                        List.of(new RagSourceDto(
                                "java-backend/01-concurrency-core.md",
                                "JDK 1.8 取消 Segment 分段锁，改为对哈希桶头节点加 synchronized，并发度提升至桶数量级别。",
                                0.92
                        ))
                ))
        );
    }
}
