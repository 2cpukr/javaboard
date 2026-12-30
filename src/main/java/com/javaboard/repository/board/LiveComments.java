package com.javaboard.repository.board;

/** A post's comments that are not deleted: how many (the site's own aside), and the id of the last one ({@code null} without any). */
public record LiveComments(long count, Long last) {
}
