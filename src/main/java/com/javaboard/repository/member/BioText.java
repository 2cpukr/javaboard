package com.javaboard.repository.member;

import java.time.Instant;

/** A member's profile text and signature together, with their nickname, for the administrator's word search. */
public record BioText(Long userId, String text, String nickname, Instant updatedAt) {
}
