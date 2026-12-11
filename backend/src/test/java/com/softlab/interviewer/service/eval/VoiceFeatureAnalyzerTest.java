package com.softlab.interviewer.service.eval;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoiceFeatureAnalyzerTest {

    private final VoiceFeatureAnalyzer analyzer = new VoiceFeatureAnalyzer();

    @Test
    void shouldCalculateRatePauseAndFillerWords() {
        List<VoiceFeatureAnalyzer.WordToken> tokens = List.of(
                new VoiceFeatureAnalyzer.WordToken("然后", 0, 500),
                new VoiceFeatureAnalyzer.WordToken("我们使用", 600, 1500),
                new VoiceFeatureAnalyzer.WordToken("ConcurrentHashMap", 4000, 5200), // 间隔 2500ms -> 长停顿
                new VoiceFeatureAnalyzer.WordToken("嗯", 5300, 5600),
                new VoiceFeatureAnalyzer.WordToken("保证线程安全", 5700, 7000)
        );

        VoiceFeatureAnalyzer.VoiceMetrics metrics = analyzer.analyze(tokens, 10_000L);

        assertEquals(10, metrics.totalDurationSec());
        assertEquals(1, metrics.longPauseCount());
        assertEquals(2, metrics.fillerWordCount());
        assertEquals(1, metrics.fillerWordsDetail().get("然后"));
        assertEquals(1, metrics.fillerWordsDetail().get("嗯"));
        assertTrue(metrics.speechRateCharsPerMin() > 0);
    }
}
