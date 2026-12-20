package com.javaboard.dto.board;

import java.time.Instant;

/** A post's group or site-wide notice period (그룹·전체 공지): {@code null} start for at once, {@code null} end for no end. */
public record WideNoticePeriod(Long id, Instant startsAt, Instant endsAt) {
}
