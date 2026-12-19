package com.javaboard.repository.poll;

import java.time.Instant;

/** A poll in the admin list: no options. */
public record PollRow(Long id, Long articleId, Long boardId, String title, Instant startsAt, Instant endsAt,
                      Integer maxChoices) {
}
