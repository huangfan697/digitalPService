package com.example.avatar.controller;

import com.example.avatar.service.PipelineService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.nio.ByteBuffer;

@Component
public class VoiceWebSocketHandler implements WebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(VoiceWebSocketHandler.class);
    private final PipelineService pipelineService;

    public VoiceWebSocketHandler(PipelineService pipelineService) {
        this.pipelineService = pipelineService;
    }

    @Override
    public Mono<Void> handle(WebSocketSession session) {
        Sinks.Many<String> outbound = Sinks.many().unicast().onBackpressureBuffer();
        pipelineService.registerSession(session.getId(), outbound);
        log.info("WS connected: {}", session.getId());

        Mono<Void> input = session.receive()
                .flatMap(msg -> {
                    if (msg.getType() == WebSocketMessage.Type.BINARY) {
                        ByteBuffer buffer = msg.getPayload().asByteBuffer();
                        return pipelineService.handleAudioChunk(session.getId(), buffer);
                    } else {
                        String text = msg.getPayloadAsText();
                        if (text.startsWith("{") && text.contains("\"cmd\"")) {
                            try {
                                var node = new com.fasterxml.jackson.databind.ObjectMapper().readTree(text);
                                if (node.has("cmd")) {
                                    pipelineService.handleCommand(session.getId(), node.get("cmd").asText());
                                    return Mono.empty();
                                }
                            } catch (Exception e) {
                                log.warn("Failed to parse command: {}", e.getMessage());
                            }
                        }
                        return pipelineService.handleText(session.getId(), text);
                    }
                })
                .doFinally(signal -> {
                    pipelineService.removeSession(session.getId());
                    outbound.tryEmitComplete();
                    log.info("WS closed: {} ({})", session.getId(), signal);
                })
                .then();

        Flux<WebSocketMessage> output = outbound.asFlux()
                .map(session::textMessage);

        Mono<Void> send = session.send(output);

        return Mono.when(input, send);
    }
}
