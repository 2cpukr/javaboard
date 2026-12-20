package com.javaboard.repository.member;

import java.time.Instant;

/** A member's nickname and when the member joined, for the banned-word search. */
public record NicknameText(Long userId, String nickname, Instant createdAt) {
}
