package com.javaboard.repository.member;

import java.time.Instant;

/** A withdrawn member due to be purged and when they withdrew (the place to read on from, {@link UserRepository#findPurgeDue}). */
public record PurgeDue(Long id, Instant withdrawnAt) {
}
