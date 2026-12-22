package com.javaboard.service.poll;

/** A member voted on the poll (published in the vote's transaction). */
public record PollVotedEvent(Long pollId) {
}
