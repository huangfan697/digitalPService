package com.example.avatar.service;

import com.example.avatar.dto.VisemeEvent;
import com.example.avatar.model.ConversationState;
import com.example.avatar.model.DownstreamMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.nio.ByteBuffer;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PipelineService {
    private static final Logger log = LoggerFactory.getLogger(PipelineService.class);

    private final AsrService asrService;
    private final LlmService llmService;
    private final TtsService ttsService;
    private final ObjectMapper objectMapper;
    private final Map<String, ConversationState> conversations = new ConcurrentHashMap<>();
    private final Map<String, Sinks.Many<String>> sinks = new ConcurrentHashMap<>();
    private final Map<String, Boolean> asrActive = new ConcurrentHashMap<>();

    public PipelineService(AsrService asrService,
                           LlmService llmService,
                           TtsService ttsService,
                           ObjectMapper objectMapper) {
        this.asrService = asrService;
        this.llmService = llmService;
        this.ttsService = ttsService;
        this.objectMapper = objectMapper;
    }

    public void registerSession(String sessionId, Sinks.Many<String> outbound) {
        conversations.put(sessionId, new ConversationState());
        sinks.put(sessionId, outbound);
    }

    public void removeSession(String sessionId) {
        conversations.remove(sessionId);
        Sinks.Many<String> sink = sinks.remove(sessionId);
        if (sink != null) {
            sink.tryEmitComplete();
        }
        asrService.stopSession(sessionId);
        asrActive.remove(sessionId);
    }

    public Mono<Void> handleAudioChunk(String sessionId, ByteBuffer audio) {
        return Mono.fromRunnable(() -> {
            if (Boolean.TRUE.equals(asrActive.get(sessionId))) {
                asrService.sendAudio(sessionId, audio);
            }
        });
    }

    public Mono<Void> handleText(String sessionId, String text) {
        if (text == null || text.isBlank()) {
            return Mono.empty();
        }
        return Mono.fromRunnable(() -> processText(sessionId, text));
    }

    public void handleCommand(String sessionId, String cmd) {
        switch (cmd) {
            case "start_asr" -> {
                asrService.startSession(sessionId, t -> processText(sessionId, t));
                asrActive.put(sessionId, true);
                send(sessionId, DownstreamMessage.command("asr_started"));
            }
            case "stop_asr" -> {
                asrService.stopSession(sessionId);
                asrActive.put(sessionId, false);
                send(sessionId, DownstreamMessage.command("asr_stopped"));
            }
            default -> log.warn("Unknown command: {}", cmd);
        }
    }

    private void processText(String sessionId, String text) {
        long t0 = System.currentTimeMillis();
        ConversationState state = conversations.computeIfAbsent(sessionId, id -> new ConversationState());
        send(sessionId, DownstreamMessage.text("asr", text));
        log.debug("ASR->LLM start session={} text={}", sessionId, text);

        String reply = llmService.reply(state, text);
        long t1 = System.currentTimeMillis();
        log.info("LLM done session={} cost={}ms text={}", sessionId, (t1 - t0), text);
        send(sessionId, DownstreamMessage.text("llm", reply));

        long t2 = System.currentTimeMillis();
        ttsService.stream(reply, new TtsService.TtsListener() {
            @Override
            public void onViseme(VisemeEvent viseme) {
                send(sessionId, DownstreamMessage.viseme(viseme));
            }

            @Override
            public void onAudio(byte[] pcm) {
                log.debug("TTS chunk session={} size={}", sessionId, pcm == null ? 0 : pcm.length);
                send(sessionId, DownstreamMessage.audio(pcm));
            }

            @Override
            public void onComplete() {
                long t3 = System.currentTimeMillis();
                log.info("TTS complete session={} cost={}ms (reply->audio)", sessionId, (t3 - t1));
                send(sessionId, DownstreamMessage.event("tts_complete"));
            }
        });
    }

    private void send(String sessionId, DownstreamMessage message) {
        if (Objects.isNull(message)) {
            return;
        }
        Sinks.Many<String> sink = sinks.get(sessionId);
        if (sink == null) {
            return;
        }
        try {
            String payload = objectMapper.writeValueAsString(message);
            sink.tryEmitNext(payload);
        } catch (JsonProcessingException e) {
            log.warn("Failed to serialize message: {}", e.getMessage());
        }
    }
}
