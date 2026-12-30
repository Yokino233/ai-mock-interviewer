package com.softlab.interviewer.service.llm;

import com.alibaba.dashscope.aigc.generation.Generation;
import com.alibaba.dashscope.aigc.generation.GenerationParam;
import com.alibaba.dashscope.aigc.generation.GenerationResult;
import com.alibaba.dashscope.common.Message;
import com.alibaba.dashscope.common.Role;
import com.alibaba.dashscope.embeddings.TextEmbedding;
import com.alibaba.dashscope.embeddings.TextEmbeddingParam;
import com.alibaba.dashscope.embeddings.TextEmbeddingResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * 阿里云百炼 DashScope 统一调用封装（qwen-plus / qwen-max / text-embedding-v3）。
 * 当未配置 DASHSCOPE_API_KEY 或网络异常时返回 Optional.empty()，由上层无缝降级至本地引擎。
 */
@Service
public class DashScopeLlmService {

    private static final Logger log = LoggerFactory.getLogger(DashScopeLlmService.class);

    @Value("${app.dashscope.api-key:}")
    private String apiKey;

    @Value("${app.dashscope.chat-model:qwen-plus}")
    private String chatModel;

    @Value("${app.dashscope.eval-model:qwen-max}")
    private String evalModel;

    @Value("${app.dashscope.embedding-model:text-embedding-v3}")
    private String embeddingModel;

    public String embeddingModelName() {
        return embeddingModel;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    public Optional<String> chat(String systemPrompt, String userPrompt) {
        return callGeneration(chatModel, systemPrompt, userPrompt, 0.7f);
    }

    public Optional<String> evaluateJson(String systemPrompt, String userPrompt) {
        return callGeneration(evalModel, systemPrompt, userPrompt, 0.2f);
    }

    public Optional<List<Double>> embed(String text) {
        if (!isConfigured() || text == null || text.isBlank()) {
            return Optional.empty();
        }
        try {
            TextEmbedding textEmbedding = new TextEmbedding();
            TextEmbeddingParam param = TextEmbeddingParam.builder()
                    .apiKey(apiKey)
                    .model(embeddingModel)
                    .texts(List.of(text.length() > 1500 ? text.substring(0, 1500) : text))
                    .build();
            TextEmbeddingResult result = textEmbedding.call(param);
            if (result != null && result.getOutput() != null
                    && result.getOutput().getEmbeddings() != null
                    && !result.getOutput().getEmbeddings().isEmpty()) {
                return Optional.ofNullable(result.getOutput().getEmbeddings().get(0).getEmbedding());
            }
        } catch (Exception e) {
            log.warn("DashScope embedding failed, falling back to lexical retrieval: {}", e.getMessage());
        }
        return Optional.empty();
    }

    private Optional<String> callGeneration(String model, String systemPrompt, String userPrompt, float temperature) {
        if (!isConfigured()) {
            return Optional.empty();
        }
        try {
            Generation gen = new Generation();
            Message sysMsg = Message.builder()
                    .role(Role.SYSTEM.getValue())
                    .content(systemPrompt)
                    .build();
            Message userMsg = Message.builder()
                    .role(Role.USER.getValue())
                    .content(userPrompt)
                    .build();

            GenerationParam param = GenerationParam.builder()
                    .apiKey(apiKey)
                    .model(model)
                    .messages(List.of(sysMsg, userMsg))
                    .resultFormat(GenerationParam.ResultFormat.MESSAGE)
                    .temperature(temperature)
                    .build();

            GenerationResult result = gen.call(param);
            if (result != null && result.getOutput() != null
                    && result.getOutput().getChoices() != null
                    && !result.getOutput().getChoices().isEmpty()) {
                String content = result.getOutput().getChoices().get(0).getMessage().getContent();
                return Optional.ofNullable(content).map(String::trim).filter(s -> !s.isBlank());
            }
        } catch (Exception e) {
            log.warn("DashScope generation ({}) failed, falling back to local engine: {}", model, e.getMessage());
        }
        return Optional.empty();
    }
}
