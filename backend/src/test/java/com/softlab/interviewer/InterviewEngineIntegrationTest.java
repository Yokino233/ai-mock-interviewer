package com.softlab.interviewer;

import com.softlab.interviewer.model.InterviewTurnResponse;
import com.softlab.interviewer.model.RagSourceDto;
import com.softlab.interviewer.model.ReportResponse;
import com.softlab.interviewer.model.StartInterviewRequest;
import com.softlab.interviewer.model.SubmitAnswerRequest;
import com.softlab.interviewer.service.eval.EvaluationReportService;
import com.softlab.interviewer.service.eval.VoiceFeatureAnalyzer;
import com.softlab.interviewer.service.interview.InterviewOrchestratorService;
import com.softlab.interviewer.service.knowledge.RagRetrievalService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:test_interviewer_db;DB_CLOSE_DELAY=-1;MODE=MySQL",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "app.knowledge-base-dir=../knowledge-base",
        "app.dashscope.api-key="
})
class InterviewEngineIntegrationTest {

    @Autowired
    private RagRetrievalService ragRetrievalService;

    @Autowired
    private InterviewOrchestratorService orchestratorService;

    @Autowired
    private EvaluationReportService evaluationReportService;

    @Test
    void shouldRetrieveLocalKnowledgeViaRag() {
        List<RagSourceDto> results = ragRetrievalService.retrieve(
                "java-backend", "ConcurrentHashMap JDK 1.8 synchronized CAS 分段锁", 3);
        assertFalse(results.isEmpty());
        assertTrue(results.stream().anyMatch(r -> r.docName().contains("01-concurrency-core.md")
                || r.docName().contains("java-001")));
    }

    @Test
    void shouldRunMultiTurnInterviewWithFollowUpAndDifferentiatedReport() {
        // 1. 高质量回答会话
        InterviewTurnResponse startGood = orchestratorService.startInterview(
                new StartInterviewRequest("java-backend", "MEDIUM", 2, null));
        assertNotNull(startGood.sessionId());
        assertEquals("MAIN", startGood.questionType());

        List<VoiceFeatureAnalyzer.WordToken> voiceTokens = List.of(
                new VoiceFeatureAnalyzer.WordToken("首先", 0, 400),
                new VoiceFeatureAnalyzer.WordToken("ConcurrentHashMap底层采用Node数组加链表加红黑树", 500, 3200),
                new VoiceFeatureAnalyzer.WordToken("然后", 3400, 3800),
                new VoiceFeatureAnalyzer.WordToken("放弃了Segment分段锁改用CAS和synchronized锁住单个哈希桶头节点", 3900, 7500)
        );
        InterviewTurnResponse followUp = orchestratorService.submitAnswer(
                startGood.sessionId(),
                new SubmitAnswerRequest(
                        "首先，JDK 1.8 中的 ConcurrentHashMap 底层采用 Node 数组加链表加红黑树结构；其次，它放弃了 JDK 1.7 的 Segment 分段锁，改用 CAS 加 synchronized 锁住单个哈希桶头节点，并通过 sizeCtl 控制初始化与多线程协助扩容 transfer。",
                        "VOICE",
                        8000L,
                        voiceTokens, startGood.turnIndex()
                ));
        assertEquals("FOLLOW_UP", followUp.questionType());
        assertFalse(followUp.ragSources().isEmpty());

        ReportResponse goodReport = evaluationReportService.generateReport(startGood.sessionId());
        assertNotNull(goodReport.dimensions());
        assertTrue(goodReport.overallScore() >= 75, "高质量回答应获得较高评分，实际: " + goodReport.overallScore());
        assertEquals(1, goodReport.voiceMetrics().fillerWordCount());
        assertFalse(goodReport.questionReviews().isEmpty());

        // 2. 敷衍回答会话（验证评分区分度）
        InterviewTurnResponse startWeak = orchestratorService.startInterview(
                new StartInterviewRequest("java-backend", "MEDIUM", 2, null));
        orchestratorService.submitAnswer(
                startWeak.sessionId(),
                new SubmitAnswerRequest("不太清楚，好像加了锁。", "TEXT", 0L, null, startWeak.turnIndex()));
        ReportResponse weakReport = evaluationReportService.generateReport(startWeak.sessionId());

        assertTrue(goodReport.overallScore() - weakReport.overallScore() >= 20,
                "高质量与敷衍回答应有明显分数区分度: good=" + goodReport.overallScore() + ", weak=" + weakReport.overallScore());
        assertFalse(evaluationReportService.getGrowthHistory("java-backend").isEmpty());
    }
}
