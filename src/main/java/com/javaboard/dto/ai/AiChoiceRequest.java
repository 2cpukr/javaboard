package com.javaboard.dto.ai;

/** Which model is asked first and which stands in ("none": no other), by their ids. */
public record AiChoiceRequest(String first, String second) {
}
