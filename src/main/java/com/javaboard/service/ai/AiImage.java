package com.javaboard.service.ai;

/**
 * A picture an AI is shown with a question.
 *
 * @param mediaType JPEG, PNG, GIF or WebP, which every AI the site knows takes
 */
public record AiImage(String mediaType, byte[] bytes) {
}
