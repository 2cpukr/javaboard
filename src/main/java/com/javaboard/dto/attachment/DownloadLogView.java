package com.javaboard.dto.attachment;

/**
 * One row of the download history for administrators.
 *
 * @param link   the post's address while it exists, otherwise null
 * @param member the member's nickname, masked like {@code ipAddress} (whole ones: {@code LogPersonal})
 * @param named  whether {@code member} is a masked nickname (not opened, a visitor or someone gone)
 */
public record DownloadLogView(Long id, String time, String board, String fileName, String type, String link,
                              String member, boolean named, String ipAddress, String userAgent) {
}
