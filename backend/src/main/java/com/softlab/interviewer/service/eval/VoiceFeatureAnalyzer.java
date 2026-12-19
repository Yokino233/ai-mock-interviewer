package com.softlab.interviewer.service.eval;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 【语音与测试 专属独立模块】语音副语言特征分析器。
 * 输入：Paraformer 实时语音返回的词级时间戳列表 + 总时长。
 * 输出：语速（字/分钟）、超过阈值的长停顿次数与最长停顿、口头禅出现频次与流畅度评语。
 * 纯算法与字符串处理，与数据库/大模型解耦，可直接通过单元测试验收。
 */
@Component
public class VoiceFeatureAnalyzer {

    /**
     * 口头禅词库（扩充版）。
     * 匹配时按长度降序处理，并对已命中的片段打掩码，避免「就是」与「就是说」、「其实」与「其实吧」重复计数。
     */
    private static final List<String> DEFAULT_FILLER_WORDS = List.of(
            // 4 字
            "怎么说呢",
            // 3 字
            "就是说", "然后呢", "其实吧", "你知道", "是不是", "之类的", "什么的",
            // 2 字
            "那个", "这个", "那么", "然后", "就是", "其实", "反正", "基本上", "对吧", "嗯嗯", "呃呃",
            // 1 字
            "嗯", "呃", "额", "啊", "哦"
    );

    private static final long LONG_PAUSE_THRESHOLD_MS = 2000L;

    /** 语速下限（字/分钟）：低于该值判定为偏慢。 */
    private static final int SPEECH_RATE_SLOW_BOUND = 140;

    /** 语速上限（字/分钟）：高于该值判定为偏快。 */
    private static final int SPEECH_RATE_FAST_BOUND = 240;

    /** 口头禅出现次数达到该值即进入「待改善」清单。 */
    private static final int FILLER_WARN_THRESHOLD = 3;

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
                continue; // 容错：允许列表中出现 null 元素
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

        String summary = buildFluencySummary(speechRate, longPauseCount, maxPauseMs, fillerTotal, fillerDetail);

        return new VoiceMetrics(totalDurationSec, speechRate, longPauseCount, maxPauseMs,
                fillerTotal, fillerDetail, summary);
    }

    // ------------------------------------------------------------------
    // 流畅度评语：语速区间 × 最长停顿 × 最高频口头禅 → 针对性面试建议
    // ------------------------------------------------------------------

    private static String buildFluencySummary(int speechRate,
                                              int longPauseCount,
                                              long maxPauseMs,
                                              int fillerTotal,
                                              Map<String, Integer> fillerDetail) {
        Pace pace = Pace.of(speechRate);

        List<String> issues = new ArrayList<>();
        if (pace != Pace.MODERATE) {
            issues.add(pace.label());
        }
        if (longPauseCount > 0) {
            issues.add("长停顿偏多");
        }
        if (fillerTotal >= FILLER_WARN_THRESHOLD) {
            issues.add("口头禅偏多");
        }

        List<String> segments = new ArrayList<>(4);
        segments.add("【语速】" + pitchSegment(pace, speechRate));
        segments.add("【停顿】" + pauseSegment(longPauseCount, maxPauseMs));
        segments.add("【口头禅】" + fillerSegment(fillerTotal, fillerDetail));
        segments.add(issues.isEmpty()
                ? "【总评】整体流畅，语速、停顿与口头禅均在合理区间，可作为标准答题状态保持。"
                : "【总评】共 " + issues.size() + " 项待改善（" + String.join("、", issues)
                        + "），建议按上述顺序逐项练习后再复测一次。");
        return String.join("\n", segments);
    }

    private static String pitchSegment(Pace pace, int speechRate) {
        return pace.label() + "（" + speechRate + " 字/分钟），" + pace.advice();
    }

    private static String pauseSegment(int longPauseCount, long maxPauseMs) {
        if (longPauseCount == 0) {
            return "未出现超过 2 秒的长停顿，句间衔接连贯。";
        }
        return "共 " + longPauseCount + " 次超过 2 秒的长停顿（最长 " + maxPauseMs + " 毫秒），"
                + "多为思路断档：开口前先用「第一、第二」搭好提纲，"
                + "真卡住时用「我换个角度补充」这类过渡句接住，不要留沉默。";
    }

    private static String fillerSegment(int fillerTotal, Map<String, Integer> fillerDetail) {
        if (fillerTotal == 0) {
            return "未检测到明显口头禅，表达干净。";
        }
        Map.Entry<String, Integer> top = topFiller(fillerDetail);
        String topWord = top == null ? "嗯" : top.getKey();
        StringBuilder sb = new StringBuilder();
        sb.append("共 ").append(fillerTotal).append(" 次");
        if (top != null) {
            sb.append("，最高频为「").append(top.getKey()).append("」（").append(top.getValue()).append(" 次）");
        }
        sb.append("。建议：把「").append(topWord)
                .append("」换成半秒静默，衔接词改用「首先/其次/因此」这类带信息的表达。");
        return sb.toString();
    }

    /** 取最高频口头禅；次数相同时优先取更长的词，保证结果稳定。 */
    private static Map.Entry<String, Integer> topFiller(Map<String, Integer> fillerDetail) {
        Map.Entry<String, Integer> top = null;
        for (Map.Entry<String, Integer> entry : fillerDetail.entrySet()) {
            if (top == null
                    || entry.getValue() > top.getValue()
                    || (entry.getValue().equals(top.getValue()) && entry.getKey().length() > top.getKey().length())) {
                top = entry;
            }
        }
        return top;
    }

    /** 语速三档：<140 偏慢 / 140~240 适中 / >240 偏快。 */
    private enum Pace {
        SLOW("语速偏慢",
                "建议：先给结论再展开，用「背景-方案-结果」三段式压缩铺垫，单题控制在 2 分钟内。"),
        MODERATE("语速适中",
                "建议：保持当前节奏，只在关键结论处主动停顿半秒加重语气。"),
        FAST("语速偏快",
                "建议：每说完一个要点停顿半秒，年限、指标、方案名等关键术语咬清楚，避免面试官跟不上。");

        private final String label;
        private final String advice;

        Pace(String label, String advice) {
            this.label = label;
            this.advice = advice;
        }

        String label() {
            return label;
        }

        String advice() {
            return advice;
        }

        static Pace of(int speechRate) {
            if (speechRate < SPEECH_RATE_SLOW_BOUND) {
                return SLOW;
            }
            if (speechRate > SPEECH_RATE_FAST_BOUND) {
                return FAST;
            }
            return MODERATE;
        }
    }

    // ------------------------------------------------------------------
    // 基础统计
    // ------------------------------------------------------------------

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
                masked.replace(idx, idx + filler.length(), String.valueOf(FILLER_MASK).repeat(filler.length()));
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
