package com.example.avatar.service;

import com.example.avatar.model.ConversationState;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class LlmService {
    private static final Logger log = LoggerFactory.getLogger(LlmService.class);

    private final WebClient webClient;

    @Value("${llm.api.base-url:https://dashscope.aliyuncs.com/compatible-mode}")
    private String baseUrl;

    @Value("${llm.api.key:}")
    private String apiKey;

    @Value("${llm.model:qwen-turbo}")
    private String model;

    public LlmService(WebClient webClient) {
        this.webClient = webClient;
    }

    /**
     * 调用通义千问（DashScope兼容模式）获取回复。可扩展 emotion 解析。
     */
    public String reply(ConversationState state, String userText) {
        if (apiKey == null || apiKey.isBlank()) {
            String fallback = localFallback(userText);
            if (state != null) {
                state.addUserTurn(userText);
                state.addAgentTurn(fallback);
            }
            return fallback;
        }

        List<Map<String, String>> messages = buildMessages(state, userText);
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);
        body.put("messages", messages);
        body.put("temperature", 0.7);

        String reply = webClient.post()
                .uri(baseUrl + "/v1/chat/completions")
                .headers(headers -> headers.setBearerAuth(apiKey))
                .bodyValue(body)
                .retrieve()
                .bodyToMono(JsonNode.class)
                .map(json -> json.at("/choices/0/message/content").asText(""))
                .timeout(Duration.ofSeconds(15))
                .onErrorResume(ex -> {
                    log.warn("LLM call failed: {}", ex.getMessage());
                    return Mono.just("（大模型调用失败，请稍后再试）");
                })
                .block();

        if (state != null) {
            state.addUserTurn(userText);
            state.addAgentTurn(reply);
        }
        return reply;
    }

    /**
     * 简单的本地兜底回复，未配置 API Key 时使用。
     */
    private String localFallback(String userText) {
        String lower = userText == null ? "" : userText.toLowerCase();
        if (lower.contains("你好") || lower.contains("hi") || lower.contains("hello")) {
            return "你好，我是课堂助教，可以和我聊课程或提问。";
        }
        if (lower.contains("讲") || lower.contains("学") || lower.contains("课程")) {
            return "今天我们可以讲分数加法的概念：同分母直接加分子，异分母先通分。";
        }
        if (lower.contains("作业") || lower.contains("练习")) {
            return "试试这个练习：计算 3/5 + 2/5，并说出步骤。";
        }
        return "收到你的问题，我会尽量用简单的方式解释：" + userText;
    }

    private List<Map<String, String>> buildMessages(ConversationState state, String userText) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", "你是一名教学助教，回答简洁、清晰，用中文。"));
        if (state != null) {
            for (String turn : state.getTurns()) {
                String[] parts = turn.split(": ", 2);
                if (parts.length == 2) {
                    String role = parts[0].equalsIgnoreCase("agent") ? "assistant" : "user";
                    messages.add(Map.of("role", role, "content", parts[1]));
                }
            }
        }
        messages.add(Map.of("role", "user", "content", userText));
        return messages;
    }
}
