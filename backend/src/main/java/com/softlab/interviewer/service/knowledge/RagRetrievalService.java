package com.softlab.interviewer.service.knowledge;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.softlab.interviewer.model.RagChunk;
import com.softlab.interviewer.model.RagSourceDto;
import com.softlab.interviewer.service.llm.DashScopeLlmService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地 RAG 混合检索引擎：
 * 1. 关键词 + 中文二元词组（Bigram）词法检索（离线可用）；
 * 2. 配置 DASHSCOPE_API_KEY 时叠加 text-embedding-v3 余弦相似度检索，并将向量持久化缓存至
 *    knowledge-base/vector-index/embeddings-cache-v2.json 避免重复计算。
 */
@Service
public class RagRetrievalService {

    private static final Logger log = LoggerFactory.getLogger(RagRetrievalService.class);
    private static final Pattern EN_WORD_PATTERN = Pattern.compile("[a-z0-9_+#.-]{2,}");

    private final KnowledgeBaseService knowledgeBaseService;
    private final DashScopeLlmService llmService;
    private final ObjectMapper objectMapper;

    private final Map<String, List<Double>> embeddingCache = new ConcurrentHashMap<>();
    private volatile boolean cacheLoaded = false;

    public RagRetrievalService(KnowledgeBaseService knowledgeBaseService,
                               DashScopeLlmService llmService,
                               ObjectMapper objectMapper) {
        this.knowledgeBaseService = knowledgeBaseService;
        this.llmService = llmService;
        this.objectMapper = objectMapper;
    }

    public List<RagSourceDto> retrieve(String roleCode, String query, int topK) {
        List<RagChunk> chunks = knowledgeBaseService.getChunksForRole(roleCode);
        if (chunks.isEmpty() || query == null || query.isBlank()) {
            return List.of();
        }

        ensureCacheLoaded();
        Optional<List<Double>> queryVecOpt = llmService.isConfigured()
                ? llmService.embed(query)
                : Optional.empty();

        Set<String> queryTokens = tokenize(query);
        List<ScoredChunk> scored = new ArrayList<>();
        boolean cacheUpdated = false;

        for (RagChunk chunk : chunks) {
            double lexicalScore = computeLexicalScore(queryTokens, chunk.content());
            double finalScore = lexicalScore;

            if (queryVecOpt.isPresent()) {
                String key = cacheKey(llmService.embeddingModelName(), chunk.content());
                List<Double> chunkVec = embeddingCache.get(key);
                if (chunkVec != null && chunkVec.size() != queryVecOpt.get().size()) chunkVec = null;
                if (chunkVec == null) {
                    Optional<List<Double>> computed = llmService.embed(chunk.content());
                    if (computed.isPresent() && computed.get().size() == queryVecOpt.get().size()) {
                        chunkVec = computed.get();
                        embeddingCache.put(key, chunkVec);
                        cacheUpdated = true;
                    }
                }
                if (chunkVec != null) {
                    double vecScore = Math.max(0.0, cosineSimilarity(queryVecOpt.get(), chunkVec));
                    finalScore = 0.65 * vecScore + 0.35 * lexicalScore;
                }
            }
            scored.add(new ScoredChunk(chunk, finalScore));
        }

        if (cacheUpdated) {
            persistCacheQuietly();
        }

        return scored.stream()
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .limit(Math.max(1, topK))
                .map(sc -> new RagSourceDto(
                        sc.chunk().docName(),
                        buildSnippet(sc.chunk().content(), queryTokens),
                        Math.round(sc.score() * 1000.0) / 1000.0
                ))
                .toList();
    }

    private double computeLexicalScore(Set<String> queryTokens, String docText) {
        if (queryTokens.isEmpty() || docText == null || docText.isBlank()) {
            return 0.0;
        }
        Set<String> docTokens = tokenize(docText);
        if (docTokens.isEmpty()) {
            return 0.0;
        }
        int overlap = 0;
        for (String token : queryTokens) {
            if (docTokens.contains(token)) {
                overlap++;
            }
        }
        return (double) overlap / Math.sqrt((double) queryTokens.size() * Math.min(docTokens.size(), 120));
    }

    private Set<String> tokenize(String text) {
        Set<String> tokens = new HashSet<>();
        String lower = text.toLowerCase(Locale.ROOT);

        // 英文/技术术语提取（如 concurrenthashmap, redis, jwt, transformer）
        Matcher m = EN_WORD_PATTERN.matcher(lower);
        while (m.find()) {
            tokens.add(m.group());
        }

        // 中文字符 2-gram 提取，零外部依赖即可实现稳健的中文语义匹配
        StringBuilder zh = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c >= '\u4e00' && c <= '\u9fff') {
                zh.append(c);
            } else {
                addBigrams(zh, tokens);
                zh.setLength(0);
            }
        }
        addBigrams(zh, tokens);
        return tokens;
    }

    private void addBigrams(StringBuilder zh, Set<String> tokens) {
        int len = zh.length();
        if (len == 1) {
            tokens.add(zh.toString());
        } else {
            for (int i = 0; i < len - 1; i++) {
                tokens.add(zh.substring(i, i + 2));
            }
        }
    }

    private double cosineSimilarity(List<Double> a, List<Double> b) {
        if (a.size() != b.size() || a.isEmpty()) {
            return 0.0;
        }
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.size(); i++) {
            double x = a.get(i);
            double y = b.get(i);
            dot += x * y;
            normA += x * x;
            normB += y * y;
        }
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    // Keep the existing 160-character context budget. Prefer complete lines containing
    // query terms instead of always sending the first paragraph to the interviewer.
    private static final int SNIPPET_SIZE = 160;

    String buildSnippet(String content, Set<String> queryTokens) {
        String text = content.replaceAll("\\s+", " ").strip();
        if (text.length() <= SNIPPET_SIZE) return text;
        int bestStart = 0;
        double best = 0;
        int cursor = 0;
        for (String line : content.split("\\R")) {
            String part = line.replaceAll("\\s+", " ").strip();
            if (part.isEmpty()) continue;
            int start = text.indexOf(part, cursor);
            if (start < 0) continue;
            cursor = start + part.length();
            if (part.startsWith("## ")) continue;
            for (int offset = 0; ; offset += SNIPPET_SIZE / 2) {
                int end = Math.min(part.length(), offset + SNIPPET_SIZE);
                Set<String> overlap = tokenize(part.substring(offset, end));
                overlap.retainAll(queryTokens);
                double score = overlap.stream().mapToDouble(t -> Math.min(6, t.length())).sum();
                if (score > best) {
                    best = score;
                    bestStart = start + offset;
                }
                if (end == part.length()) break;
            }
        }
        int start = Math.min(bestStart, text.length() - SNIPPET_SIZE);
        if (start > 0 && Character.isLowSurrogate(text.charAt(start))) start--;
        int end = start + SNIPPET_SIZE;
        if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) end--;
        return (start == 0 ? "" : "…") + text.substring(start, end) + (end == text.length() ? "" : "…");
    }

    // A section number is not a content identity: edits, reordering and model changes
    // must not reuse the previous vector. Identical inputs can share an embedding.
    static String cacheKey(String model, String content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(content.getBytes(StandardCharsets.UTF_8));
            return model + ":" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private synchronized void ensureCacheLoaded() {
        if (cacheLoaded) {
            return;
        }
        Path cacheFile = getCacheFile();
        if (Files.exists(cacheFile)) {
            try {
                Map<String, List<Double>> loaded = objectMapper.readValue(cacheFile.toFile(), new TypeReference<>() {});
                embeddingCache.putAll(loaded);
                log.info("Loaded {} cached embeddings from {}", loaded.size(), cacheFile);
            } catch (IOException e) {
                log.warn("Failed to read embedding cache: {}", e.getMessage());
            }
        }
        cacheLoaded = true;
    }

    private synchronized void persistCacheQuietly() {
        try {
            Path cacheFile = getCacheFile();
            Files.createDirectories(cacheFile.getParent());
            Path pending = Files.createTempFile(cacheFile.getParent(), "embeddings-v2-", ".tmp");
            try {
                objectMapper.writeValue(pending.toFile(), embeddingCache);
                try {
                    Files.move(pending, cacheFile, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ex) {
                    Files.move(pending, cacheFile, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(pending);
            }
        } catch (IOException e) {
            log.warn("Failed to persist embedding cache: {}", e.getMessage());
        }
    }

    private Path getCacheFile() {
        return knowledgeBaseService.resolveBaseDir()
                .resolve("vector-index")
                .resolve("embeddings-cache-v2.json");
    }

    private record ScoredChunk(RagChunk chunk, double score) {
    }
}
