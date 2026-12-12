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
 * 1. 关键词 + 中文二元词组（Bigram）词法检索（零延迟、离线可用）；
 * 2. 配置 DASHSCOPE_API_KEY 时叠加 text-embedding-v3 余弦相似度检索，并将向量持久化缓存至
 *    knowledge-base/vector-index/embeddings-cache.json 避免重复计算。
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
                List<Double> chunkVec = embeddingCache.get(chunk.id());
                if (chunkVec == null) {
                    Optional<List<Double>> computed = llmService.embed(chunk.content());
                    if (computed.isPresent()) {
                        chunkVec = computed.get();
                        embeddingCache.put(chunk.id(), chunkVec);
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
                        buildSnippet(sc.chunk().content()),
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

    private String buildSnippet(String content) {
        String compact = content.replaceAll("\\s+", " ").trim();
        return compact.length() > 160 ? compact.substring(0, 160) + "..." : compact;
    }

    private synchronized void ensureCacheLoaded() {
        if (cacheLoaded) {
            return;
        }
        cacheLoaded = true;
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
    }

    private synchronized void persistCacheQuietly() {
        try {
            Path cacheFile = getCacheFile();
            Files.createDirectories(cacheFile.getParent());
            objectMapper.writeValue(cacheFile.toFile(), embeddingCache);
        } catch (IOException e) {
            log.warn("Failed to persist embedding cache: {}", e.getMessage());
        }
    }

    private Path getCacheFile() {
        return knowledgeBaseService.resolveBaseDir()
                .resolve("vector-index")
                .resolve("embeddings-cache.json");
    }

    private record ScoredChunk(RagChunk chunk, double score) {
    }
}
