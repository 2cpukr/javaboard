package com.javaboard.dto.message;

/** A member the viewer blocked: their public id (to unblock; never the numeric id), name and since when. */
/** @param unblockFrom the date from which the block may be lifted, {@code null} when it may be now */
public record BlockView(String key, String name, String since, String unblockFrom) {
}
