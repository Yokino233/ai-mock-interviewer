package com.softlab.interviewer.controller;

import com.softlab.interviewer.service.tts.TtsService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/tts")
public class TtsController {

    private final TtsService ttsService;

    public TtsController(TtsService ttsService) {
        this.ttsService = ttsService;
    }

    @GetMapping(value = "/stream", produces = "audio/mpeg")
    public ResponseEntity<StreamingResponseBody> stream(
            @RequestParam String text,
            @RequestParam(required = false) String voice) {
        if (!ttsService.isConfigured() || text == null || text.isBlank()) {
            return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
        }
        StreamingResponseBody body = out -> ttsService.streamSynthesize(text, voice, out);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "audio/mpeg")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType("audio/mpeg"))
                .body(body);
    }

    @PostMapping("/speak")
    public ResponseEntity<byte[]> speak(@RequestBody Map<String, String> body) {
        String text = body == null ? "" : body.getOrDefault("text", "");
        String voice = body == null ? null : body.get("voice");

        Optional<byte[]> audioOpt = ttsService.synthesize(text, voice);
        if (audioOpt.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "audio/mpeg")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(MediaType.parseMediaType("audio/mpeg"))
                .body(audioOpt.get());
    }
}
