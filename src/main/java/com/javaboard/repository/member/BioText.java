package com.javaboard.repository.member;

import java.time.Instant;

/** A member's profile text and signature together, the profile's document when it was written in the web editor, and their nickname, for the administrator's word search. */
public record BioText(Long userId, String text, String bioDoc, String nickname, Instant updatedAt) {
}
