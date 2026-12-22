package com.javaboard.dto.message;

/**
 * What an answer starts with: its title, and the message answered as text the writer may put under their answer
 * ({@code quote}, starting with a blank line; empty when there is nothing to quote).
 */
public record MessageReply(String title, String quote) {

    public static final MessageReply NONE = new MessageReply(null, "");
}
