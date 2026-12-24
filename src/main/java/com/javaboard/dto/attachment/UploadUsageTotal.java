package com.javaboard.dto.attachment;

/** One member's uploads in a period: files and their size in all. */
public record UploadUsageTotal(Long userId, long count, long bytes) {
}
