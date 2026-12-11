package com.softlab.interviewer.service.eval;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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

        assertAll(
                () -> assertEquals(10, metrics.totalDurationSec()),
                () -> assertEquals(1, metrics.longPauseCount()),
                () -> assertEquals(2500L, metrics.maxPauseMs()),
                () -> assertEquals(2, metrics.fillerWordCount()),
                () -> assertEquals(1, metrics.fillerWordsDetail().get("然后")),
                () -> assertEquals(1, metrics.fillerWordsDetail().get("嗯")),
                () -> assertTrue(metrics.speechRateCharsPerMin() > 0)
        );
    }

    /** 边界 1：null 入参 / 空列表 / 非正时长，全部归零并给出固定提示语。 */
    @Test
    void shouldReturnZeroMetricsForEmptyOrInvalidInput() {
        VoiceFeatureAnalyzer.VoiceMetrics nullTokens = analyzer.analyze(null, 10_000L);
        VoiceFeatureAnalyzer.VoiceMetrics emptyTokens = analyzer.analyze(List.of(), 10_000L);
        VoiceFeatureAnalyzer.VoiceMetrics zeroDuration = analyzer.analyze(
                List.of(new VoiceFeatureAnalyzer.WordToken("你好", 0, 500)), 0L);

        for (VoiceFeatureAnalyzer.VoiceMetrics metrics : List.of(nullTokens, emptyTokens, zeroDuration)) {
            assertAll(
                    () -> assertEquals(0, metrics.totalDurationSec()),
                    () -> assertEquals(0, metrics.speechRateCharsPerMin()),
                    () -> assertEquals(0, metrics.longPauseCount()),
                    () -> assertEquals(0L, metrics.maxPauseMs()),
                    () -> assertEquals(0, metrics.fillerWordCount()),
                    () -> assertTrue(metrics.fillerWordsDetail().isEmpty()),
                    () -> assertEquals("未检测到有效语音输入。", metrics.fluencySummary())
            );
        }
    }

    /** 边界 2：中英文标点全部过滤，净字数 = 18；纯标点 token 计入 0 字。 */
    @Test
    void shouldIgnoreChineseAndEnglishPunctuationWhenCountingChars() {
        List<VoiceFeatureAnalyzer.WordToken> tokens = List.of(
                new VoiceFeatureAnalyzer.WordToken("你好，世界！", 0, 500),        // 4
                new VoiceFeatureAnalyzer.WordToken("Hello, world!", 600, 1200),   // 10
                new VoiceFeatureAnalyzer.WordToken("（AI）《测试》", 1300, 1800),  // 4
                new VoiceFeatureAnalyzer.WordToken("……——", 1900, 2000)            // 0
        );

        VoiceFeatureAnalyzer.VoiceMetrics metrics = analyzer.analyze(tokens, 60_000L);

        assertAll(
                () -> assertEquals(60, metrics.totalDurationSec()),
                () -> assertEquals(18, metrics.speechRateCharsPerMin()),
                () -> assertEquals(0, metrics.fillerWordCount())
        );
    }

    /** 边界 3：间隔恰好 2000ms 计为长停顿、1999ms 不计；负间隔容错为 0；maxPauseMs 取最大值。 */
    @Test
    void shouldTreatGapExactlyAtThresholdAsLongPauseAndTrackLongestGap() {
        List<VoiceFeatureAnalyzer.WordToken> tokens = List.of(
                new VoiceFeatureAnalyzer.WordToken("第一", 0, 500),
                new VoiceFeatureAnalyzer.WordToken("第二", 2500, 3000),   // gap 2000 -> 计一次长停顿
                new VoiceFeatureAnalyzer.WordToken("第三", 4999, 5400),   // gap 1999 -> 不计
                new VoiceFeatureAnalyzer.WordToken("第四", 5000, 5500)    // gap -400 -> 容错为 0
        );

        VoiceFeatureAnalyzer.VoiceMetrics metrics = analyzer.analyze(tokens, 6_000L);

        assertAll(
                () -> assertEquals(1, metrics.longPauseCount()),
                () -> assertEquals(2000L, metrics.maxPauseMs())
        );
    }

    /** 边界 4：重叠口头禅不重复计数（"就是说" 不再额外计 "就是"，"其实吧" 不再额外计 "其实"）。 */
    @Test
    void shouldNotDoubleCountOverlappingFillerWords() {
        List<VoiceFeatureAnalyzer.WordToken> tokens = List.of(
                new VoiceFeatureAnalyzer.WordToken("就是说", 0, 500),
                new VoiceFeatureAnalyzer.WordToken("然后", 600, 1000),
                new VoiceFeatureAnalyzer.WordToken("其实吧", 1100, 1500),
                new VoiceFeatureAnalyzer.WordToken("这个", 1600, 1900)
        );

        VoiceFeatureAnalyzer.VoiceMetrics metrics = analyzer.analyze(tokens, 5_000L);

        assertAll(
                () -> assertEquals(4, metrics.fillerWordCount()),
                () -> assertEquals(1, metrics.fillerWordsDetail().get("就是说")),
                () -> assertEquals(1, metrics.fillerWordsDetail().get("其实吧")),
                () -> assertNull(metrics.fillerWordsDetail().get("就是")),
                () -> assertNull(metrics.fillerWordsDetail().get("其实"))
        );
    }
}
