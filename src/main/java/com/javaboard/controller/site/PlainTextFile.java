package com.javaboard.controller.site;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** The answer of an address that is one text file administrators wrote (robots.txt, ads.txt, llms.txt). */
public final class PlainTextFile {

    private PlainTextFile() {
    }

    /** The text as it is. */
    public static ResponseEntity<String> of(String text) {
        return ResponseEntity.ok().contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8)).body(text + "\n");
    }

    /** The text, or 404 without one: whoever asks takes it that the site has no such file. */
    public static ResponseEntity<String> ifWritten(String text) {
        return text.isEmpty() ? ResponseEntity.notFound().build() : of(text);
    }
}
