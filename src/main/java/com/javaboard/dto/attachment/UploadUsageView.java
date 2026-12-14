package com.javaboard.dto.attachment;

/** One member's uploads on one day for administrators: files and their total size ({@code size} shown, e.g. "12.5 MB"). */
public record UploadUsageView(String member, int count, long bytes, String size) {
}
