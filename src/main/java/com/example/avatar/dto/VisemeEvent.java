package com.example.avatar.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class VisemeEvent {
    private String phoneme;
    private double start;
    private double end;
}
