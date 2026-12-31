package com.javaboard.dto.ai;

/** A model to add to the list: its company's id, its name there, and dollars for a million tokens read and written. */
public record AiModelRequest(String ai, String name, String input, String output) {
}
