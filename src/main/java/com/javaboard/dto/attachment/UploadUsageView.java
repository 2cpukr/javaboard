package com.javaboard.dto.attachment;

/** One member's uploads in a period for administrators: files and their total size ({@code size}, e.g. "12.5 MB"). */
public record UploadUsageView(String member, long count, String size) {
}
