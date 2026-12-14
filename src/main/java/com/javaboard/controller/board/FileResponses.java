package com.javaboard.controller.board;

import com.javaboard.service.storage.FileToSend;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/**
 * Responses carrying a member's uploaded file (attachments, editor images): the browser may not guess another type or
 * run anything in it, even when it is opened as a page (sandbox), and it is never kept in shared caches (a CDN), since
 * who may see it is checked on every request. Pictures shown in a post ({@link #shown}) are kept by the browser for
 * {@value #SHOWN_DAYS} days, so reading the post again does not download them again (a file's address never shows
 * another file); downloads and originals ({@link #send}) are recorded each time and never kept.
 */
final class FileResponses {

    /** Nothing in a sent file may run, load or be framed, even if opened as a page. */
    static final String FILE_POLICY = "default-src 'none'; img-src 'self'; style-src 'unsafe-inline'; sandbox";

    static final int SHOWN_DAYS = 30;

    private FileResponses() {
    }

    /** A picture shown in a post (preview, thumbnail, editor image): kept by this browser only. */
    static ResponseEntity<Resource> shown(FileToSend file) {
        return respond(file, ContentDisposition.inline(), "private, max-age=" + SHOWN_DAYS * 86_400L);
    }

    static ResponseEntity<Resource> send(FileToSend file, ContentDisposition.Builder disposition) {
        return respond(file, disposition, "private, no-store");
    }

    private static ResponseEntity<Resource> respond(FileToSend file, ContentDisposition.Builder disposition,
                                                    String cacheControl) {
        var type = file.mediaType() == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(file.mediaType());
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.filename(file.name(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", FILE_POLICY)
                .header(HttpHeaders.CACHE_CONTROL, cacheControl)
                .body(new FileSystemResource(file.path()));
    }
}
