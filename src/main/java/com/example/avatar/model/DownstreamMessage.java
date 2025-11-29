package com.example.avatar.model;

import com.example.avatar.dto.VisemeEvent;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DownstreamMessage {
    private MessageType type;
    private String role;
    private String text;
    private byte[] audio; // base64 encoded by Jackson
    private VisemeEvent viseme;
    private String event;
    private String emotion;
    private String command;

    public static DownstreamMessage text(String role, String text) {
        return DownstreamMessage.builder()
                .type(MessageType.TEXT)
                .role(role)
                .text(text)
                .build();
    }

    public static DownstreamMessage audio(byte[] pcm16k) {
        return DownstreamMessage.builder()
                .type(MessageType.AUDIO)
                .audio(pcm16k)
                .build();
    }

    public static DownstreamMessage viseme(VisemeEvent viseme) {
        return DownstreamMessage.builder()
                .type(MessageType.VISEME)
                .viseme(viseme)
                .build();
    }

    public static DownstreamMessage event(String name) {
        return DownstreamMessage.builder()
                .type(MessageType.EVENT)
                .event(name)
                .build();
    }

    public static DownstreamMessage command(String cmd) {
        return DownstreamMessage.builder()
                .type(MessageType.COMMAND)
                .command(cmd)
                .build();
    }
}
