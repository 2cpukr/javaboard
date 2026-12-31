package com.javaboard.dto.ai;

/**
 * One AI's prompt on the screen of what it is asked for.
 *
 * @param open  its prompt is the one shown first
 * @param first the prompt it starts with, for going back to it
 */
public record AiPromptView(String ai, String name, boolean hasKey, boolean open, String prompt, String first) {
}
