package com.softlab.interviewer.service.eval;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 【队员 C 专属独立模块】语音副语言特征分析器。
 * 输入：Paraformer 实时语音返回的词级时间戳列表 + 总时长。
 * 输出：语速（字/分钟）、超过阈值的长停顿次数与最长停顿、口头禅出现频次与流畅度评语。
 * 纯算法与字符串处理，与数据库/大模型解耦，可直接通过单元测试验收。
 */
@Component
public class VoiceFeatureAnalyzer {

    /**
     * 口头禅词库（扩充版）。
     * 匹配时按长度降序处理，并对已命中的片段打掩码，避免“就是”与“就是说”、“其实”与“其实吧”重复计数。
     */
    private static final List<String> DEFAULT_FILLER_WORDS = List.of(
            // 4 字
            "怎么说呢",
            // 3 字
            "就是说", "然后呢", "其实吧", "你知道", "是不是", "之类的", "什么的",
            // 2 字
            "那个", "这个", "那么", "然后", "就是", "其实", "反正", "基本上", "对吧",
            "嗯嗯", "呃呃",
            // 1 字
            "嗯", "呃", "额", "啊", "哦"
    );

    private static final long LONG_PAUSE_THRESHOLD_MS = 2000L;

    /** 掩码字符：不可见，且不会与任何词条匹配。 */
    private static final char FILLER_MASK = '\u0000';

    public record WordToken(String text, long beginTimeMs, long endTimeMs) {}

    public record VoiceMetrics(
            int totalDurationSec,
            int speechRateCharsPerMin,
            int longPauseCount,
            long maxPauseMs,
            int fillerWordCount,
            Map<String, Integer> fillerWordsDetail,
            String fluencySummary
    ) {}

    public VoiceMetrics analyze(List<WordToken> tokens, long totalDurationMs) {
        if (tokens == null || tokens.isEmpty() || totalDurationMs <= 0) {
            return new VoiceMetrics(0, 0, 0, 0L, 0, Map.of(), "未检测到有效语音输入。");
        }

        int totalChars = 0;
        int longPauseCount = 0;
        long maxPauseMs = 0L;
        StringBuilder fullText = new StringBuilder();

        WordToken previous = null;
        for (WordToken current : tokens) {
            if (current == null) {
                continue;   // 容错：允许列表中出现 null 元素
            }

            if (current.text() != null) {
                String cleaned = current.text().trim();
                totalChars += netCharCount(cleaned);
                fullText.append(cleaned);
            }

            if (previous != null) {
                // 容错：时间戳乱序时按 0 处理，避免产生负停顿
                long gap = Math.max(0L, current.beginTimeMs() - previous.endTimeMs());
                maxPauseMs = Math.max(maxPauseMs, gap);
                if (gap >= LONG_PAUSE_THRESHOLD_MS) {
                    longPauseCount++;
                }
            }
            previous = current;
        }

        int totalDurationSec = (int) Math.max(1L, Math.round(totalDurationMs / 1000.0));
        int speechRate = (int) Math.round(totalChars * 60000.0 / totalDurationMs);

        Map<String, Integer> fillerDetail = countFillers(fullText.toString());
        int fillerTotal = fillerDetail.values().stream().mapToInt(Integer::intValue).sum();

        String paceLabel = speechRate < 140 ? "语速偏慢" : (speechRate > 260 ? "语速偏快" : "语速适中");
        String summary = String.format("%s（%d字/分钟），共检测到 %d 次超过2秒的长停顿（最长 %d 毫秒），口头禅 %d 次。",
                paceLabel, speechRate, longPauseCount, maxPauseMs, fillerTotal);

        return new VoiceMetrics(totalDurationSec, speechRate, longPauseCount, maxPauseMs,
                fillerTotal, fillerDetail, summary);
    }

    /** 净字数：只统计字母与数字（含 CJK 汉字），过滤中英文标点、空白与符号。 */
    private static int netCharCount(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int count = 0;
        int i = 0;
        while (i < text.length()) {
            int codePoint = text.codePointAt(i);
            if (Character.isLetterOrDigit(codePoint)) {
                count++;
            }
            i += Character.charCount(codePoint);
        }
        return count;
    }

    /** 口头禅统计：长词优先 + 命中掩码，保证同一段文本不被多个词条重复计入。 */
    private Map<String, Integer> countFillers(String text) {
        Map<String, Integer> detail = new LinkedHashMap<>();
        if (text == null || text.isEmpty()) {
            return detail;
        }

        StringBuilder masked = new StringBuilder(text);
        List<String> ordered = new ArrayList<>(DEFAULT_FILLER_WORDS);
        ordered.sort(Comparator.comparingInt(String::length).reversed());

        for (String filler : ordered) {
            int count = 0;
            int idx = 0;
            while ((idx = masked.indexOf(filler, idx)) != -1) {
                masked.replace(idx, idx + filler.length(),
                        String.valueOf(FILLER_MASK).repeat(filler.length()));
                count++;
                idx += filler.length();
            }
            if (count > 0) {
                detail.put(filler, count);
            }
        }
        return detail;
    }
}
