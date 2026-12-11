package com.softlab.interviewer.service.eval;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 【队员 C 专属独立模块】语音副语言特征分析器。
 * 输入：Paraformer 实时语音返回的词级时间戳列表 + 总时长。
 * 输出：语速（字/分钟）、超过阈值的长停顿次数、口头禅出现频次与流畅度评语。
 * 纯算法与字符串处理，与数据库/大模型解耦，可直接通过单元测试验收。
 */
@Component
public class VoiceFeatureAnalyzer {

    private static final List<String> DEFAULT_FILLER_WORDS = List.of("然后", "那个", "就是", "嗯", "呃", "其实");
    private static final long LONG_PAUSE_THRESHOLD_MS = 2000L;

    public record WordToken(String text, long beginTimeMs, long endTimeMs) {}

    public record VoiceMetrics(
            int totalDurationSec,
            int speechRateCharsPerMin,
            int longPauseCount,
            int fillerWordCount,
            Map<String, Integer> fillerWordsDetail,
            String fluencySummary
    ) {}

    public VoiceMetrics analyze(List<WordToken> tokens, long totalDurationMs) {
        if (tokens == null || tokens.isEmpty() || totalDurationMs <= 0) {
            return new VoiceMetrics(0, 0, 0, 0, Map.of(), "未检测到有效语音输入。");
        }

        int totalChars = 0;
        int longPauseCount = 0;
        StringBuilder fullText = new StringBuilder();

        for (int i = 0; i < tokens.size(); i++) {
            WordToken current = tokens.get(i);
            if (current.text() != null) {
                String cleaned = current.text().trim();
                totalChars += cleaned.length();
                fullText.append(cleaned);
            }
            if (i > 0) {
                long gap = current.beginTimeMs() - tokens.get(i - 1).endTimeMs();
                if (gap >= LONG_PAUSE_THRESHOLD_MS) {
                    longPauseCount++;
                }
            }
        }

        int totalDurationSec = (int) Math.max(1, Math.round(totalDurationMs / 1000.0));
        int speechRate = (int) Math.round(totalChars * 60000.0 / totalDurationMs);

        Map<String, Integer> fillerDetail = new LinkedHashMap<>();
        int fillerTotal = 0;
        String joined = fullText.toString();
        for (String filler : DEFAULT_FILLER_WORDS) {
            int count = countOccurrences(joined, filler);
            if (count > 0) {
                fillerDetail.put(filler, count);
                fillerTotal += count;
            }
        }

        String paceLabel = speechRate < 140 ? "语速偏慢" : (speechRate > 260 ? "语速偏快" : "语速适中");
        String summary = String.format("%s（%d字/分钟），共检测到 %d 次超过2秒的长停顿，口头禅 %d 次。",
                paceLabel, speechRate, longPauseCount, fillerTotal);

        return new VoiceMetrics(totalDurationSec, speechRate, longPauseCount, fillerTotal, fillerDetail, summary);
    }

    private int countOccurrences(String text, String target) {
        int count = 0;
        int idx = 0;
        while ((idx = text.indexOf(target, idx)) != -1) {
            count++;
            idx += target.length();
        }
        return count;
    }
}
