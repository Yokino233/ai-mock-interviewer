package com.softlab.interviewer.service.tts;

import com.alibaba.dashscope.audio.tts.SpeechSynthesisResult;
import com.alibaba.dashscope.audio.ttsv2.SpeechSynthesisAudioFormat;
import com.alibaba.dashscope.audio.ttsv2.SpeechSynthesisParam;
import com.alibaba.dashscope.audio.ttsv2.SpeechSynthesizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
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

    @Value("${app.dashscope.speech-api-key:${app.dashscope.api-key:}}")
    private String apiKey;

    @Value("${app.dashscope.tts-model:cosyvoice-v2}")
    private String ttsModel;

    @Value("${app.dashscope.tts-voice:longxiaochun_v2}")
    private String defaultVoice;

    private final ConcurrentHashMap<String, byte[]> audioCache = new ConcurrentHashMap<>();

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * 真·流式边合成边输出：首帧音频到达（~0.4s）即刻 flush 至客户端，大幅降低首字开声延迟；
     * 同时在服务端顺手缓存完整 MP3，后续重播 0ms 瞬开。
     */
    public void streamSynthesize(String text, String requestedVoice, OutputStream out) throws IOException {
        if (!isConfigured() || text == null || text.isBlank()) {
            return;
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
            out.write(cached);
            out.flush();
            return;
        }

        SpeechSynthesisParam param = SpeechSynthesisParam.builder()
                .apiKey(apiKey)
                .model(ttsModel)
                .voice(voice)
                .format(SpeechSynthesisAudioFormat.MP3_22050HZ_MONO_256KBPS)
                .build();

        ByteArrayOutputStream collector = new ByteArrayOutputStream();
        try {
            SpeechSynthesizer synthesizer = new SpeechSynthesizer(param, null);
            synthesizer.callAsFlowable(cleanText).blockingForEach((SpeechSynthesisResult result) -> {
                if (result == null || result.getAudioFrame() == null) {
                    return;
                }
                ByteBuffer frame = result.getAudioFrame();
                if (!frame.hasRemaining()) {
                    return;
                }
                byte[] chunk = new byte[frame.remaining()];
                frame.get(chunk);
                try {
                    out.write(chunk);
                    out.flush();
                    collector.write(chunk);
                } catch (IOException ioEx) {
                    throw new RuntimeException(ioEx);
                }
            });
            byte[] fullAudio = collector.toByteArray();
            if (fullAudio.length > 0) {
                if (audioCache.size() > 60) {
                    audioCache.clear();
                }
                audioCache.put(cacheKey, fullAudio);
            }
        } catch (Exception e) {
            log.debug("CosyVoice streaming stopped or failed ({}): {}", voice, e.getMessage());
        }
    }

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
                    .format(SpeechSynthesisAudioFormat.MP3_22050HZ_MONO_256KBPS)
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
