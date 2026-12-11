package com.softlab.interviewer.service.asr;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.BinaryMessage;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

/**
 * 实时语音识别 WebSocket 代理网关 (/ws/asr)。
 * Day 3 核心任务：接入阿里云百炼 DashScope Recognition (paraformer-realtime-v2)，
 * 将前端推送的 16kHz 16-bit 单声道 PCM 帧实时转发至 Paraformer，并将字幕与词级时间戳推回前端。
 */
@Component
public class AsrWebSocketHandler extends AbstractWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(AsrWebSocketHandler.class);

    @Value("${app.dashscope.api-key:}")
    private String apiKey;

    @Value("${app.dashscope.asr-model:paraformer-realtime-v2}")
    private String asrModel;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        log.info("ASR WebSocket connected: sessionId={}, model={}, keyConfigured={}",
                session.getId(), asrModel, apiKey != null && !apiKey.isBlank());
        session.sendMessage(new TextMessage(
                "{\"type\":\"READY\",\"message\":\"ASR WebSocket connected\",\"model\":\"" + asrModel + "\"}"
        ));
    }

    @Override
    protected void handleBinaryMessage(WebSocketSession session, BinaryMessage message) {
        // TODO (Day 3): 将 message.getPayload() 转发给 DashScope Recognition.sendAudioFrame(...)
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String payload = message.getPayload();
        log.debug("ASR control message from {}: {}", session.getId(), payload);
        if (payload.contains("\"stop\"")) {
            session.sendMessage(new TextMessage("{\"type\":\"STOPPED\"}"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        log.info("ASR WebSocket closed: sessionId={}, status={}", session.getId(), status);
    }
}
