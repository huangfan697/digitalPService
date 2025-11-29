package com.example.avatar.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatTtsResponse {
    private String reply;
    private String audio; // base64 PCM16k
    private String emotion;
}
