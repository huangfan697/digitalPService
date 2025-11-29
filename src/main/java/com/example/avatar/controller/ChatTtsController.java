package com.example.avatar.controller;

import com.example.avatar.dto.ChatRequest;
import com.example.avatar.dto.ChatTtsResponse;
import com.example.avatar.model.ConversationState;
import com.example.avatar.service.LlmService;
import com.example.avatar.service.TtsService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.util.Base64Utils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/chat-tts")
public class ChatTtsController {
    private final LlmService llmService;
    private final TtsService ttsService;

    public ChatTtsController(LlmService llmService, TtsService ttsService) {
        this.llmService = llmService;
        this.ttsService = ttsService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ChatTtsResponse> chatWithTts(@Valid @RequestBody ChatRequest request) {
        // Note: Conversation state per HTTP request is stateless; can be extended with sessionId mapping
        ConversationState state = new ConversationState();
        String reply = llmService.reply(state, request.getText());
        String emotion = null; // LlmService 可扩展返回情绪

        byte[] audio = ttsService.synthesize(reply);
        String base64 = audio == null ? "" : Base64Utils.encodeToString(audio);
        return Mono.just(new ChatTtsResponse(reply, base64, emotion));
    }
}
