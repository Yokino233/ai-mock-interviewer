package com.softlab.interviewer.service.interview;

import com.fasterxml.jackson.core.type.TypeReference;
import com.softlab.interviewer.service.traffic.TrafficPolicy;
import com.softlab.interviewer.service.idempotency.InterviewOperations;
import com.softlab.interviewer.service.idempotency.InterviewOperations.Prepared;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.softlab.interviewer.entity.InterviewSessionEntity;
import com.softlab.interviewer.entity.InterviewTurnEntity;
import com.softlab.interviewer.model.InterviewTurnResponse;
import com.softlab.interviewer.model.QuestionItem;
import com.softlab.interviewer.model.RagSourceDto;
import com.softlab.interviewer.model.SessionSummaryDto;
import com.softlab.interviewer.model.StartInterviewRequest;
import com.softlab.interviewer.model.SubmitAnswerRequest;
import com.softlab.interviewer.repository.InterviewSessionRepository;
import com.softlab.interviewer.repository.InterviewTurnRepository;
import com.softlab.interviewer.service.auth.AuthContext;
import com.softlab.interviewer.service.knowledge.KnowledgeBaseService;
import com.softlab.interviewer.service.knowledge.RagRetrievalService;
import com.softlab.interviewer.service.llm.DashScopeLlmService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 模拟面试核心编排引擎：
 * 管理面试会话状态机、岗位化抽题、简历定向开场题、RAG 考点检索与 DashScope 动态追问。
 */
@Service
public class InterviewOrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(InterviewOrchestratorService.class);

    private final InterviewSessionRepository sessionRepository;
    private final InterviewTurnRepository turnRepository;
    private final KnowledgeBaseService knowledgeBaseService;
    private final RagRetrievalService ragRetrievalService;
    private final DashScopeLlmService llmService;
    private final ObjectMapper objectMapper;
    private final InterviewOperations operations;
    private final TrafficPolicy policy;

    public InterviewOrchestratorService(InterviewSessionRepository sessionRepository,
                                        InterviewTurnRepository turnRepository,
                                        KnowledgeBaseService knowledgeBaseService,
                                        RagRetrievalService ragRetrievalService,
                                        DashScopeLlmService llmService,
                                        ObjectMapper objectMapper,
                                        InterviewOperations operations, TrafficPolicy policy) {
        this.policy = policy;
        this.operations = operations;
        this.sessionRepository = sessionRepository;
        this.turnRepository = turnRepository;
        this.knowledgeBaseService = knowledgeBaseService;
        this.ragRetrievalService = ragRetrievalService;
        this.llmService = llmService;
        this.objectMapper = objectMapper;
    }

    public InterviewTurnResponse startInterview(StartInterviewRequest request) {
        return startInterview(request, null);
    }

    public InterviewTurnResponse startInterview(StartInterviewRequest request, String clientKey) {
        if (clientKey != null && (clientKey.isBlank() || clientKey.length() > 128)) {
            throw new IllegalArgumentException("无效的开场请求标识");
        }
        String key = clientKey == null ? UUID.randomUUID().toString() : clientKey;
        String operation = "start:" + operations.fingerprint(List.of(AuthContext.getCurrentUserId(), key));
        return operations.replayable(operation, operation, request, InterviewTurnResponse.class,
                () -> prepareOpening(request));
    }

    private Prepared<InterviewTurnResponse> prepareOpening(StartInterviewRequest request) {
        String roleCode = (request != null && request.roleCode() != null && !request.roleCode().isBlank())
                ? request.roleCode().trim()
                : "java-backend";
        String difficulty = (request != null && request.difficulty() != null && !request.difficulty().isBlank())
                ? request.difficulty().trim().toUpperCase()
                : "MEDIUM";
        String resumeText = (request != null && request.resumeText() != null) ? request.resumeText().trim() : "";

        KnowledgeBaseService.RoleRubric rubric = knowledgeBaseService.getRubric(roleCode);
        List<QuestionItem> pool = knowledgeBaseService.getQuestions(roleCode, null);
        if (pool.isEmpty()) {
            throw new IllegalStateException("该岗位题库为空，请检查 knowledge-base/" + roleCode + "/questions.json");
        }

        if (llmService.isConfigured()) policy.admit();
        int desiredCount = (request != null && request.maxQuestions() != null && request.maxQuestions() > 0)
                ? Math.min(request.maxQuestions(), 8)
                : 4;
        List<QuestionItem> selected = selectBalancedQuestions(pool, desiredCount, difficulty);

        String sessionId = "sess-" + UUID.randomUUID();
        InterviewSessionEntity session = new InterviewSessionEntity();
        session.setId(sessionId);
        session.setUserId(AuthContext.getCurrentUserId());
        session.setRoleCode(roleCode);
        session.setRoleName(rubric.name());
        session.setDifficulty(difficulty);
        session.setResumeText(resumeText);
        session.setStatus("IN_PROGRESS");
        session.setCurrentQuestionIndex(0);
        session.setFollowUpCountOnCurrent(0);
        session.setMaxQuestions(selected.size() + (resumeText.isBlank() ? 0 : 1));
        session.setQuestionIdsJson(toJson(selected.stream().map(QuestionItem::id).toList()));
        session.setCreatedAt(LocalDateTime.now());

        // 如果候选人粘贴了简历/项目经历，第 1 题优先做定向简历深挖
        String firstQuestionText;
        String firstQuestionId = null;
        String firstType;
        if (!resumeText.isBlank()) {
            firstType = "RESUME";
            firstQuestionText = generateResumeOpeningQuestion(rubric.name(), resumeText);
        } else {
            QuestionItem firstQ = selected.get(0);
            firstType = "MAIN";
            firstQuestionId = firstQ.id();
            firstQuestionText = firstQ.title();
            session.setCurrentQuestionIndex(1);
        }

        List<RagSourceDto> ragSources = ragRetrievalService.retrieve(roleCode, firstQuestionText, 2);

        InterviewTurnEntity turn = new InterviewTurnEntity();
        turn.setSessionId(sessionId);
        turn.setTurnIndex(1);
        turn.setQuestionId(firstQuestionId);
        turn.setQuestionType(firstType);
        turn.setQuestionText(firstQuestionText);
        turn.setRagSourcesJson(toJson(ragSources));
        turn.setCreatedAt(LocalDateTime.now());

        String greeting = String.format("你好！欢迎参加【%s】模拟面试。接下来我会结合岗位考点和你的回答进行多轮动态追问，请放松发挥。我们开始第一题：",
                rubric.name());

        var response = new InterviewTurnResponse(
                sessionId,
                roleCode,
                rubric.name(),
                session.getStatus(),
                1,
                1,
                session.getMaxQuestions(),
                firstType,
                greeting,
                firstQuestionText,
                false,
                ragSources
        );
        return new Prepared<>(response, () -> {
            sessionRepository.save(session);
            turnRepository.save(turn);
        });
    }

    public InterviewTurnResponse submitAnswer(String sessionId, SubmitAnswerRequest request) {
        InterviewSessionEntity session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("面试会话不存在: " + sessionId));
        assertSessionOwner(session);

        if (request == null || request.turnIndex() == null || request.turnIndex() < 1) {
            throw new IllegalArgumentException("请传入正在回答的 turnIndex，旧版客户端请刷新。");
        }
        if (request.answerText() == null || request.answerText().isBlank()) {
            throw new IllegalArgumentException("回答内容不能为空。");
        }
        var normalized = new SubmitAnswerRequest(request.answerText().trim(),
                request.answerMode() == null ? "TEXT" : request.answerMode(),
                request.audioDurationMs() == null ? 0L : request.audioDurationMs(),
                request.wordTokens() == null ? List.of() : List.copyOf(request.wordTokens()), request.turnIndex());
        String scope = "session:" + session.getId();
        return operations.replayable(scope, "answer:" + session.getId() + ":" + request.turnIndex(),
                normalized, InterviewTurnResponse.class, () -> prepareAnswer(session.getId(), normalized));
    }

    private Prepared<InterviewTurnResponse> prepareAnswer(String sessionId, SubmitAnswerRequest request) {
        InterviewSessionEntity session = sessionRepository.findById(sessionId).orElseThrow();
        assertSessionOwner(session);
        if ("COMPLETED".equals(session.getStatus())) {
            throw new IllegalStateException("该场面试已结束，请直接查看评估报告。");
        }
        String answerText = request.answerText();
        InterviewTurnEntity currentTurn = latest(sessionId);
        if (currentTurn.getTurnIndex() != request.turnIndex() || currentTurn.getAnsweredAt() != null) {
            throw new IllegalStateException("面试轮次已变化，请核对当前题目。");
        }
        if (llmService.isConfigured()) policy.admit();
        currentTurn.setUserAnswer(answerText);
        currentTurn.setAnswerMode(request.answerMode());
        currentTurn.setAudioDurationMs(request.audioDurationMs());
        if (!request.wordTokens().isEmpty()) {
            currentTurn.setWordTokensJson(toJson(request.wordTokens()));
        }
        currentTurn.setAnsweredAt(LocalDateTime.now());

        // 结合当前问题与候选人回答，实时检索本地知识库 Top-3 考点片段
        List<RagSourceDto> ragSources = ragRetrievalService.retrieve(
                session.getRoleCode(),
                currentTurn.getQuestionText() + " " + answerText,
                3
        );
        currentTurn.setRagSourcesJson(toJson(ragSources));


        List<String> plannedIds = parseStringList(session.getQuestionIdsJson());
        QuestionItem currentQuestionItem = knowledgeBaseService.findQuestionById(
                session.getRoleCode(), currentTurn.getQuestionId());

        // 决策：是否对当前题目进行一次动态深挖追问
        boolean shouldFollowUp = shouldTriggerFollowUp(session, currentTurn, answerText, currentQuestionItem);
        if (shouldFollowUp) {
            session.setFollowUpCountOnCurrent(session.getFollowUpCountOnCurrent() + 1);

            FollowUpDecision decision = generateFollowUp(session, currentTurn, currentQuestionItem, ragSources);
            int nextTurnIdx = currentTurn.getTurnIndex() + 1;
            var next = nextTurn(sessionId, nextTurnIdx, currentTurn.getQuestionId(), "FOLLOW_UP", decision.question(), ragSources);

            var response = new InterviewTurnResponse(
                    sessionId,
                    session.getRoleCode(),
                    session.getRoleName(),
                    session.getStatus(),
                    nextTurnIdx,
                    Math.max(1, session.getCurrentQuestionIndex()),
                    session.getMaxQuestions(),
                    "FOLLOW_UP",
                    decision.reply(),
                    decision.question(),
                    false,
                    ragSources
            );
            return commitAnswer(session, currentTurn, next, response);
        }

        // 进入下一道主问题，或结束本场面试
        int nextMainIdx = session.getCurrentQuestionIndex();
        if (nextMainIdx < plannedIds.size()) {
            QuestionItem nextQ = knowledgeBaseService.findQuestionById(session.getRoleCode(), plannedIds.get(nextMainIdx));
            if (nextQ != null) {
                session.setCurrentQuestionIndex(nextMainIdx + 1);
                session.setFollowUpCountOnCurrent(0);

                String transitionReply = generateTransitionReply(session, currentTurn, nextQ.title());
                int nextTurnIdx = currentTurn.getTurnIndex() + 1;
                List<RagSourceDto> nextRag = ragRetrievalService.retrieve(session.getRoleCode(), nextQ.title(), 2);
                var next = nextTurn(sessionId, nextTurnIdx, nextQ.id(), "MAIN", nextQ.title(), nextRag);

                var response = new InterviewTurnResponse(
                        sessionId,
                        session.getRoleCode(),
                        session.getRoleName(),
                        session.getStatus(),
                        nextTurnIdx,
                        session.getCurrentQuestionIndex() + (session.getResumeText().isBlank() ? 0 : 1),
                        session.getMaxQuestions(),
                        "MAIN",
                        transitionReply,
                        nextQ.title(),
                        false,
                        nextRag
                );
                return commitAnswer(session, currentTurn, next, response);
            }
        }

        // 所有题目已完成
        session.setStatus("COMPLETED");
        session.setCompletedAt(LocalDateTime.now());

        var response = new InterviewTurnResponse(
                sessionId,
                session.getRoleCode(),
                session.getRoleName(),
                "COMPLETED",
                currentTurn.getTurnIndex(),
                session.getMaxQuestions(),
                session.getMaxQuestions(),
                "FINISHED",
                "好的，今天的技术面试到这里就全部结束了！感谢你的认真作答，系统正在为你生成多维度评估报告与复盘建议。",
                null,
                true,
                ragSources
        );
        return commitAnswer(session, currentTurn, null, response);
    }

    private Prepared<InterviewTurnResponse> commitAnswer(InterviewSessionEntity session,
            InterviewTurnEntity answered, InterviewTurnEntity next, InterviewTurnResponse response) {
        return new Prepared<>(response, () -> {
            turnRepository.save(answered);
            sessionRepository.save(session);
            if (next != null) turnRepository.save(next);
        });
    }

    private InterviewTurnEntity latest(String id) {
        var turns = turnRepository.findBySessionIdOrderByTurnIndexAsc(id);
        if (turns.isEmpty()) throw new IllegalStateException("未找到当前面试轮次。");
        return turns.get(turns.size() - 1);
    }

    public Map<String, Object> getSessionDetail(String sessionId) {
        InterviewSessionEntity session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("面试会话不存在: " + sessionId));
        assertSessionOwner(session);
        List<InterviewTurnEntity> turns = turnRepository.findBySessionIdOrderByTurnIndexAsc(sessionId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("session", session);
        result.put("turns", turns);
        return result;
    }

    public List<SessionSummaryDto> listSessions() {
        return sessionRepository.findByUserIdOrderByCreatedAtDesc(AuthContext.getCurrentUserId())
                .stream()
                .map(s -> new SessionSummaryDto(
                        s.getId(),
                        s.getRoleCode(),
                        s.getRoleName(),
                        s.getDifficulty(),
                        s.getStatus(),
                        s.getCurrentQuestionIndex(),
                        s.getMaxQuestions(),
                        s.getCreatedAt(),
                        s.getCompletedAt()
                ))
                .toList();
    }

    private void assertSessionOwner(InterviewSessionEntity session) {
        String owner = session.getUserId();
        String currentUser = AuthContext.getCurrentUserId();
        if (owner != null && !owner.isBlank() && !owner.equals(currentUser)) {
            throw new IllegalArgumentException("无权操作其他用户的面试会话");
        }
    }

    /**
     * 答辩演示辅助：根据当前轮次的题目考点或 RAG 片段，生成一段结构化高分参考回答。
     */
    public String generateDemoAnswer(String sessionId, Integer requestedTurn) {
        InterviewSessionEntity session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new IllegalArgumentException("面试会话不存在: " + sessionId));
        assertSessionOwner(session);
        String id = session.getId();
        int index = requestedTurn == null ? latest(id).getTurnIndex() : requestedTurn;
        return operations.replayable("session:" + id, "demo:" + id + ":" + index, index, String.class, () -> {
            var active = sessionRepository.findById(id).orElseThrow();
            var turn = latest(id);
            if (!"IN_PROGRESS".equals(active.getStatus()) || turn.getTurnIndex() != index) {
                throw new IllegalStateException("当前题目已变化。");
            }
            if (llmService.isConfigured()) policy.admit();
            return new Prepared<>(buildDemoAnswer(active, turn), () -> {});
        });
    }

    private String buildDemoAnswer(InterviewSessionEntity session, InterviewTurnEntity currentTurn) {
        // 主问题直接基于题库 keyPoints 0ms 组织高分口语化回答
        if ("MAIN".equals(currentTurn.getQuestionType()) && currentTurn.getQuestionId() != null) {
            QuestionItem qItem = knowledgeBaseService.findQuestionById(session.getRoleCode(), currentTurn.getQuestionId());
            if (qItem != null && qItem.keyPoints() != null && !qItem.keyPoints().isEmpty()) {
                StringBuilder sb = new StringBuilder("关于这个问题，我分以下几个核心要点来回答：");
                for (int i = 0; i < qItem.keyPoints().size(); i++) {
                    sb.append("\n").append(i + 1).append("）").append(qItem.keyPoints().get(i)).append("；");
                }
                sb.append("\n总结来说，在实际工程落地中我会结合压测指标、异常处理和可维护性来做权衡与兜底。");
                return sb.toString();
            }
        }

        // 追问或简历题：结合当前问题与本地 RAG 考点由大模型生成精炼高分参考答
        if (llmService.isConfigured()) {
            String systemPrompt = String.format(
                    "你是一位扎实的【%s】校招候选人，请针对面试官的提问，用第一人称口语化、总分结构给出一段专业准确的高分示范回答（120-180字，不要用 Markdown 标题或星号）。" +
                    "请直接开门见山切入技术要点作答，严禁出现“这个问题问得很好”“非常好的问题”“感谢面试官”等客套寒暄语。",
                    session.getRoleName()
            );
            String userPrompt = "面试官问题：" + currentTurn.getQuestionText();
            Optional<String> llmAns = llmService.chat(systemPrompt, userPrompt);
            if (llmAns.isPresent()) {
                return llmAns.get();
            }
        }

        return "首先，我会从底层原理和核心链路切入分析这个问题；其次，在高并发与异常边界下通过幂等校验、超时降级和监控告警做好兜底；最后在项目实践中结合压测数据和日志指标持续迭代优化。";
    }

    private boolean shouldTriggerFollowUp(InterviewSessionEntity session,
                                          InterviewTurnEntity currentTurn,
                                          String answerText,
                                          QuestionItem questionItem) {
        if ("FOLLOW_UP".equals(currentTurn.getQuestionType())) {
            return false;
        }
        if (session.getFollowUpCountOnCurrent() >= 1) {
            return false;
        }
        // 主问题或简历题，只要有预设追问或启用了大模型，默认触发 1 次针对性深挖，体现动态追问能力
        return llmService.isConfigured()
                || "RESUME".equals(currentTurn.getQuestionType())
                || (questionItem != null && questionItem.followUps() != null && !questionItem.followUps().isEmpty())
                || answerText.length() < 80;
    }

    private FollowUpDecision generateFollowUp(InterviewSessionEntity session,
                                              InterviewTurnEntity currentTurn,
                                              QuestionItem questionItem,
                                              List<RagSourceDto> ragSources) {
        if (llmService.isConfigured()) {
            StringBuilder ragCtx = new StringBuilder();
            for (RagSourceDto src : ragSources) {
                ragCtx.append("- [").append(src.docName()).append("] ").append(src.snippet()).append("\n");
            }
            String systemPrompt = String.format(
                    "你是一位专业、真实且严谨的【%s】技术面试官，正在与候选人面对面交流。" +
                    "请严格基于候选人刚才的实际回答（禁止编造候选人没说过的内容），用第二人称“你”先给出 1 句自然口语化的简短反馈（禁止出现“候选人”等第三人称词汇），再提出 1 个切中要害的深挖追问。" +
                    "如果对方回答过短、答非所问或只输入无意义字符，请温和提示“这块暂时没思路没关系，我把问题拆细一点问你”，再给出引导性追问。" +
                    "请严格按两行输出：\n点评：<第二人称一句话反馈>\n追问：<一个具体追问>",
                    session.getRoleName()
            );
            String userPrompt = String.format(
                    "原问题：%s\n候选人回答：%s\n本地知识库考点参考：\n%s",
                    currentTurn.getQuestionText(), currentTurn.getUserAnswer(), ragCtx
            );
            Optional<String> llmOut = llmService.chat(systemPrompt, userPrompt);
            if (llmOut.isPresent()) {
                return parseFollowUpText(llmOut.get());
            }
        }

        String fallbackQ = (questionItem != null && questionItem.followUps() != null && !questionItem.followUps().isEmpty())
                ? questionItem.followUps().get(0)
                : "你刚才提到的方案在高并发或极端异常场景下可能会遇到什么瓶颈？你会怎么排查和兜底？";
        return new FollowUpDecision("你的思路有一定道理，我顺着刚才的细节再追问一步：", fallbackQ);
    }

    private String generateTransitionReply(InterviewSessionEntity session,
                                           InterviewTurnEntity currentTurn,
                                           String nextQuestionTitle) {
        if (llmService.isConfigured()) {
            String systemPrompt = "你是真实严谨的技术面试官，正在用第二人称“你”与候选人对话。"
                    + "请严格依据候选人的实际回答，用 1 句简短自然的话承接并过渡到下一题（不要重复下一题全文，不超过 45 字）。"
                    + "严禁编造候选人没说过的内容！如果候选人回答很敷衍、极短、答非所问或只是无意义字符（如“1”“不知道”），绝不能夸奖对方，应客观温和地表示“没关系，这部分我们先过，接下来看看下一题”。";
            String userPrompt = "上一题：" + currentTurn.getQuestionText()
                    + "\n候选人实际回答：" + currentTurn.getUserAnswer()
                    + "\n即将进入的下一题：" + nextQuestionTitle;
            Optional<String> out = llmService.chat(systemPrompt, userPrompt);
            if (out.isPresent()) {
                return out.get();
            }
        }
        return "好的，这道题我们就聊到这里。接下来我们看下一道题：";
    }

    private String generateResumeOpeningQuestion(String roleName, String resumeText) {
        if (llmService.isConfigured()) {
            String systemPrompt = String.format(
                    "你是【%s】技术面试官。请阅读候选人提供的简历或项目经历片段，提出 1 个直击技术架构、难点排查或个人贡献的开场深挖问题（只输出问题本身，不超过 90 字）。",
                    roleName
            );
            Optional<String> out = llmService.chat(systemPrompt, "候选人简历/项目经历：\n" + resumeText);
            if (out.isPresent()) {
                return out.get();
            }
        }
        return "我看到你简历中提到的项目经历很有意思。请介绍其中你主导的核心模块：当时的技术选型依据是什么，上线前后遇到过最棘手的问题是如何定位并解决的？";
    }

    private FollowUpDecision parseFollowUpText(String raw) {
        String reply = "好的，顺着你的回答我再深挖一个细节：";
        String question = raw;
        for (String line : raw.split("\\R")) {
            String t = line.trim();
            if (t.startsWith("点评：") || t.startsWith("点评:")) {
                reply = t.substring(3).trim();
            } else if (t.startsWith("追问：") || t.startsWith("追问:")) {
                question = t.substring(3).trim();
            }
        }
        return new FollowUpDecision(reply, question);
    }

    private InterviewTurnEntity nextTurn(String sessionId, int turnIndex, String questionId,
            String questionType, String questionText, List<RagSourceDto> ragSources) {
        InterviewTurnEntity next = new InterviewTurnEntity();
        next.setSessionId(sessionId);
        next.setTurnIndex(turnIndex);
        next.setQuestionId(questionId);
        next.setQuestionType(questionType);
        next.setQuestionText(questionText);
        next.setRagSourcesJson(toJson(ragSources));
        next.setCreatedAt(LocalDateTime.now());
        return next;
    }

    private List<QuestionItem> selectBalancedQuestions(List<QuestionItem> pool, int count, String difficulty) {
        // 先随机洗牌，确保每次模拟面试抽到不同题目；同类别内优先匹配所选难度
        List<QuestionItem> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled);
        if (difficulty != null && !difficulty.isBlank()) {
            shuffled.sort((a, b) -> {
                boolean am = difficulty.equalsIgnoreCase(a.difficulty());
                boolean bm = difficulty.equalsIgnoreCase(b.difficulty());
                return Boolean.compare(bm, am);
            });
        }

        List<QuestionItem> result = new ArrayList<>();
        List<String> preferredOrder = List.of("TECHNICAL", "SCENARIO", "PROJECT", "BEHAVIORAL");
        for (String cat : preferredOrder) {
            if (result.size() >= count) break;
            shuffled.stream()
                    .filter(q -> cat.equalsIgnoreCase(q.category()) && !result.contains(q))
                    .findFirst()
                    .ifPresent(result::add);
        }
        for (QuestionItem q : shuffled) {
            if (result.size() >= count) break;
            if (!result.contains(q)) {
                result.add(q);
            }
        }
        return result;
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            log.warn("JSON serialization error: {}", e.getMessage());
            return "[]";
        }
    }

    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private record FollowUpDecision(String reply, String question) {
    }
}
