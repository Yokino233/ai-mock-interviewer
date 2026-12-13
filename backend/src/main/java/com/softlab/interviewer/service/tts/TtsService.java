package com.softlab.interviewer.service.tts;

import com.alibaba.dashscope.audio.ttsv2.SpeechSynthesisAudioFormat;
import com.alibaba.dashscope.audio.ttsv2.SpeechSynthesisParam;
import com.alibaba.dashscope.audio.ttsv2.SpeechSynthesizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 阿里云百炼 CosyVoice 神经拟真语音合成服务（TTS）。
 * 相比浏览器原生 speechSynthesis 机械音，CosyVoice v2 具备极高拟真度与自然停顿。
 */
@Service
public class TtsService {

    private static final Logger log = LoggerFactory.getLogger(TtsService.class);
    private static final Map<String, String> VOICE_MAP = Map.of(
            "longxiaochun", "longxiaochun_v2",
            "longxiaochun_v2", "longxiaochun_v2",
            "longcheng", "longcheng_v2",
            "longcheng_v2", "longcheng_v2",
            "longwan", "longwan_v2",
            "longwan_v2", "longwan_v2",
            "longshu", "longshu_v2",
            "longshu_v2", "longshu_v2"
    );

    @Value("${app.dashscope.api-key:}")
    private String apiKey;

    @Value("${app.dashscope.tts-model:cosyvoice-v2}")
    private String ttsModel;

    @Value("${app.dashscope.tts-voice:longxiaochun_v2}")
    private String defaultVoice;

    private final ConcurrentHashMap<String, byte[]> audioCache = new ConcurrentHashMap<>();

    public Optional<byte[]> synthesize(String text, String requestedVoice) {
        if (apiKey == null || apiKey.isBlank() || text == null || text.isBlank()) {
            return Optional.empty();
        }
        String cleanText = text.trim();
        if (cleanText.length() > 600) {
            cleanText = cleanText.substring(0, 600);
        }
        String voice = (requestedVoice != null && VOICE_MAP.containsKey(requestedVoice))
                ? VOICE_MAP.get(requestedVoice)
                : defaultVoice;

        String cacheKey = voice + "::" + cleanText;
        byte[] cached = audioCache.get(cacheKey);
        if (cached != null) {
            return Optional.of(cached);
        }

        try {
            SpeechSynthesisParam param = SpeechSynthesisParam.builder()
                    .apiKey(apiKey)
                    .model(ttsModel)
                    .voice(voice)
                    .format(SpeechSynthesisAudioFormat.MP3_16000HZ_MONO_128KBPS)
                    .build();

            SpeechSynthesizer synthesizer = new SpeechSynthesizer(param, null);
            ByteBuffer buffer = synthesizer.call(cleanText);
            if (buffer == null || !buffer.hasRemaining()) {
                return Optional.empty();
            }
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);

            if (audioCache.size() > 60) {
                audioCache.clear();
            }
            audioCache.put(cacheKey, bytes);
            return Optional.of(bytes);
        } catch (Exception e) {
            log.warn("CosyVoice TTS synthesis failed ({}): {}", voice, e.getMessage());
            return Optional.empty();
        }
    }
}
