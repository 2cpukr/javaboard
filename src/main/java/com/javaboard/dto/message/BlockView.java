package com.javaboard.dto.message;

/** A member the viewer blocked: their public id (to unblock; never the numeric id), name and since when. */
public record BlockView(String key, String name, String since) {
}
