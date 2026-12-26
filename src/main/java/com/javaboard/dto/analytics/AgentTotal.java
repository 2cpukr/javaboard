package com.javaboard.dto.analytics;

/** One User-Agent's requests and blocked requests over a period; {@code id} is one of its rows, which stands for it in links. */
public record AgentTotal(Long id, String userAgent, long requests, long blocked) {
}
