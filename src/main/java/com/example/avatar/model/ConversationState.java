package com.example.avatar.model;

import lombok.Data;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.stream.Collectors;

@Data
public class ConversationState {
    private final Deque<String> turns = new ArrayDeque<>();
    private final int maxTurns = 20;

    public void addUserTurn(String text) {
        addTurn("user: " + text);
    }

    public void addAgentTurn(String text) {
        addTurn("agent: " + text);
    }

    public List<String> history() {
        return turns.stream().toList();
    }

    private void addTurn(String text) {
        if (turns.size() >= maxTurns) {
            turns.removeFirst();
        }
        turns.addLast(text);
    }
}
