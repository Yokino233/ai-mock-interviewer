package com.softlab.interviewer.service.asr;

import com.alibaba.dashscope.audio.asr.recognition.Recognition;
import com.alibaba.dashscope.audio.asr.recognition.RecognitionParam;
import com.alibaba.dashscope.audio.asr.recognition.RecognitionResult;
import com.alibaba.dashscope.audio.asr.recognition.timestamp.Sentence;
import com.alibaba.dashscope.audio.asr.recognition.timestamp.Word;
import com.alibaba.dashscope.common.ResultCallback;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 实时语音识别 WebSocket 代理网关 (/ws/asr)。
 * 接收前端采集的 16kHz / 16-bit / 单声道 PCM 音频帧，实时转发至阿里云百炼 Paraformer (paraformer-realtime-v2)，
 * 并将实时字幕与词级时间戳推送回前端，供面试间实时显示与 VoiceFeatureAnalyzer 分析语速/停顿/口头禅。
 */
@Component
public class AsrWebSocketHandler extends AbstractWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(AsrWebSocketHandler.class);

    private final ObjectMapper objectMapper;
    private final Map<String, Recognition> activeRecognitions = new ConcurrentHashMap<>();

    @Value("${app.dashscope.speech-api-key:${app.dashscope.api-key:}}")
    private String apiKey;

    @Value("${app.dashscope.asr-model:paraformer-realtime-v2}")
    private String asrModel;

    public AsrWebSocketHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        boolean configured = apiKey != null && !apiKey.isBlank();
        log.info("ASR WebSocket connected: sessionId={}, model={}, keyConfigured={}",
                session.getId(), asrModel, configured);
        sendJson(session, Map.of(
                "type", "READY",
                "model", asrModel,
                "configured", configured,
                "message", configured ? "实时语音通道已就绪" : "未配置 DASHSCOPE_SPEECH_API_KEY / DASHSCOPE_API_KEY，请使用文字模式作答"
        ));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        try {
            JsonNode node = objectMapper.readTree(message.getPayload());
            String action = node.path("action").asText("");
            if ("start".equalsIgnoreCase(action)) {
                startRecognition(session);
            } else if ("stop".equalsIgnoreCase(action)) {
                stopRecognition(session);
            }
        } catch (Exception e) {
            log.warn("Invalid ASR control message from {}: {}", session.getId(), e.getMessage());
        }
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        Recognition recognition = activeRecognitions.get(session.getId());
        if (recognition == null) {
            return;
        }
        try {
            ByteBuffer payload = message.getPayload();
            ByteBuffer copy = ByteBuffer.allocate(payload.remaining());
            copy.put(payload);
            copy.flip();
            recognition.sendAudioFrame(copy);
        } catch (Exception e) {
            log.warn("Failed to forward audio frame for {}: {}", session.getId(), e.getMessage());
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.info("ASR WebSocket closed: sessionId={}, status={}", session.getId(), status);
        cleanupRecognition(session.getId());
    }

    private void startRecognition(WebSocketSession session) {
        cleanupRecognition(session.getId());

        if (apiKey == null || apiKey.isBlank()) {
            sendJson(session, Map.of(
                    "type", "ERROR",
                    "message", "后端未配置 DASHSCOPE_API_KEY，已自动为您保留文字输入模式。"
            ));
            return;
        }

        try {
            Recognition recognition = new Recognition();
            RecognitionParam param = RecognitionParam.builder()
                    .apiKey(apiKey)
                    .model(asrModel)
                    .format("pcm")
                    .sampleRate(16000)
                    // 保留口头禅（嗯/然后/那个等），以便 VoiceFeatureAnalyzer 准确评估流畅度
                    .disfluencyRemovalEnabled(false)
                    .build();

            recognition.call(param, new ResultCallback<>() {
                @Override
                public void onEvent(RecognitionResult result) {
                    if (result == null || result.getSentence() == null) {
                        return;
                    }
                    Sentence sentence = result.getSentence();
                    String text = sentence.getText() == null ? "" : sentence.getText();
                    boolean isFinal = result.isSentenceEnd();

                    List<Map<String, Object>> wordsList = new ArrayList<>();
                    if (sentence.getWords() != null) {
                        for (Word w : sentence.getWords()) {
                            Map<String, Object> wMap = new LinkedHashMap<>();
                            wMap.put("text", w.getText() == null ? "" : w.getText());
                            wMap.put("beginTimeMs", w.getBeginTime());
                            wMap.put("endTimeMs", w.getEndTime());
                            wordsList.add(wMap);
                        }
                    }

                    Map<String, Object> msg = new LinkedHashMap<>();
                    msg.put("type", isFinal ? "FINAL" : "PARTIAL");
                    msg.put("text", text);
                    msg.put("isFinal", isFinal);
                    msg.put("words", wordsList);
                    sendJson(session, msg);
                }

                @Override
                public void onComplete() {
                    sendJson(session, Map.of("type", "COMPLETED", "message", "本轮语音识别已结束"));
                }

                @Override
                public void onError(Exception e) {
                    log.error("Paraformer ASR error for session {}: {}", session.getId(), e.getMessage());
                    sendJson(session, Map.of(
                            "type", "ERROR",
                            "message", "实时语音识别异常：" + e.getMessage() + "（可直接切换文字输入）"
                    ));
                }
            });

            activeRecognitions.put(session.getId(), recognition);
            sendJson(session, Map.of("type", "STARTED", "message", "正在聆听，请开始回答..."));
        } catch (Exception e) {
            log.error("Failed to start Paraformer recognition for {}", session.getId(), e);
            sendJson(session, Map.of(
                    "type", "ERROR",
                    "message", "启动实时语音识别失败：" + e.getMessage()
            ));
        }
    }

    private void stopRecognition(WebSocketSession session) {
        Recognition recognition = activeRecognitions.remove(session.getId());
        if (recognition != null) {
            try {
                recognition.stop();
            } catch (Exception e) {
                log.debug("Ignoring stop error for {}: {}", session.getId(), e.getMessage());
            }
        }
        sendJson(session, Map.of("type", "STOPPED", "message", "已停止录音"));
    }

    private void cleanupRecognition(String sessionId) {
        Recognition recognition = activeRecognitions.remove(sessionId);
        if (recognition != null) {
            try {
                recognition.stop();
            } catch (Exception ignored) {
            }
        }
    }

    private void sendJson(WebSocketSession session, Map<String, Object> payload) {
        if (session == null || !session.isOpen()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(payload);
            synchronized (session) {
                if (session.isOpen()) {
                    session.sendMessage(new TextMessage(json));
                }
            }
        } catch (Exception e) {
            log.debug("Failed to send ASR WebSocket message to {}: {}", session.getId(), e.getMessage());
        }
    }
}
