package com.javaboard.dto.attachment;

/**
 * One attachment as a post shows it. Images show in the post ({@code imageUrl}, at most the board's width:
 * {@code displayWidth}/{@code displayHeight} when known) and, when the board allows it, open as the original.
 *
 * @param downloadUrl null for an image (never a download) and when the viewer may not download
 * @param originalUrl null unless the board offers the original and the viewer may download
 */
public record AttachmentView(Long id, String name, String size, long downloads, boolean image, String imageUrl,
                             Integer displayWidth, Integer displayHeight, String downloadUrl, String originalUrl) {
}
