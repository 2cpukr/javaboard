package com.javaboard.dto.ai;

/** Which AI is asked first and which stands in ("none": no other). */
public record AiChoiceRequest(String first, String second) {
}
